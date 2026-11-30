<?php

namespace App\Console\Commands;

use App\Models\Game;
use Illuminate\Console\Command;
use Illuminate\Support\Facades\File;
use Illuminate\Support\Facades\Http;
use Illuminate\Support\Str;
use Throwable;

class ImportGameCovers extends Command
{
    protected $signature = 'retro:import-covers
        {--limit=10 : Maximum ennyi jatekot ellenoriz}
        {--offset=0 : Ennyi rekordot hagy ki az elejerol}
        {--force : A mar importalt boritokat is ujra letolti}';

    protected $description = 'Jatekboritok keresese es mentese SteamGridDB API-bol';

    // Ezt a hat kepet mar eleve tartalmazta a korabbi, mukodo weboldal.
    private const EXISTING_IMAGES = [
        'Grand Theft Auto: San Andreas' => 'gta-san-andreas.jpg',
        'Need for Speed: Underground 2' => 'nfs-underground-2.jpg',
        'Warcraft III: Reign of Chaos' => 'warcraft-iii.jpg',
        'The Elder Scrolls III: Morrowind' => 'morrowind.jpg',
        'Max Payne' => 'max-payne.jpg',
        'Age of Empires II: The Conquerors' => 'age-of-empires-ii.jpg',
    ];

    public function handle(): int
    {
        $apiKey = trim((string) config('retro_covers.steamgriddb_api_key', ''));
        if ($apiKey === '') {
            $this->error('Nincs API-kulcs. A backend/.env fajlhoz add hozza: STEAMGRIDDB_API_KEY=ide_a_kulcs');
            $this->line('Ezutan: php artisan config:clear');
            return self::FAILURE;
        }

        $limit = (int) $this->option('limit');
        $offset = (int) $this->option('offset');
        if ($limit < 1 || $limit > 1000 || $offset < 0) {
            $this->error('A --limit 1 es 1000 kozott lehet, az --offset nem lehet negativ.');
            return self::FAILURE;
        }

        $games = Game::query()->orderBy('id')->offset($offset)->limit($limit)->get();
        $directory = public_path('images/covers');
        File::ensureDirectoryExists($directory);

        $ok = 0;
        $skipped = 0;
        $notFound = 0;
        $problems = [];
        $force = (bool) $this->option('force');

        foreach ($games as $game) {
            $title = $game->title;
            $savedImage = (string) ($game->cover_image ?? '');
            if (!$force && $savedImage !== '' && is_file(public_path($savedImage))) {
                $this->line("[megvan] {$title}");
                ++$skipped;
                continue;
            }
            $legacyImage = self::EXISTING_IMAGES[$title] ?? null;
            if (!$force && $legacyImage && is_file(public_path('images/' . $legacyImage))) {
                $this->line("[mar van kep] {$title}");
                ++$skipped;
                continue;
            }

            try {
                $searchUrl = 'https://www.steamgriddb.com/api/v2/search/autocomplete/' . rawurlencode($title);
                $response = Http::withToken($apiKey)->acceptJson()->timeout(18)->get($searchUrl);
                if ($response->status() === 401 || $response->status() === 403) {
                    $this->error('SteamGridDB API: ervenytelen vagy letiltott API-kulcs (401/403).');
                    return self::FAILURE;
                }
                if ($response->status() === 429) {
                    $this->error('SteamGridDB API: keresi korlat (429). Kesobb folytathatod.');
                    return self::FAILURE;
                }
                $results = $response->successful() ? $response->json('data', []) : [];
                if (!is_array($results)) {
                    $results = [];
                }

                // Csak egyertelmuen azonosithato cimre toltunk le kepet.
                // Ha a kiadasi ev valoban elter, nem rendelunk hozza teves boritot.
                $matches = array_values(array_filter($results, fn ($item) =>
                    is_array($item) && isset($item['name'], $item['id'])
                    && $this->normalize((string) $item['name']) === $this->normalize($title)
                ));

                $match = $this->chooseGame($matches, $game->release_year ? (int) $game->release_year : null);
                if ($match === null) {
                    $this->line("[nincs biztos egyezes] {$title}");
                    $problems[] = [$game->id, $title, 'Nincs pontos cim/ev egyezes'];
                    ++$notFound;
                    continue;
                }

                $gridId = (int) $match['id'];
                $gridsResponse = Http::withToken($apiKey)->acceptJson()->timeout(18)
                    ->get("https://www.steamgriddb.com/api/v2/grids/game/{$gridId}", [
                        'dimensions' => '600x900',
                    ]);
                if ($gridsResponse->status() === 429) {
                    $this->error('SteamGridDB API: keresi korlat (429). Kesobb folytathatod.');
                    return self::FAILURE;
                }
                $grids = $gridsResponse->successful() ? $gridsResponse->json('data', []) : [];
                $url = null;
                foreach (is_array($grids) ? $grids : [] as $grid) {
                    if (is_array($grid) && !empty($grid['url']) && $this->trustedImageUrl((string) $grid['url'])) {
                        $url = (string) $grid['url'];
                        break;
                    }
                }
                if ($url === null) {
                    $this->line("[nincs 600x900 borito] {$title}");
                    $problems[] = [$game->id, $title, 'Nincs megfelelo borito'];
                    ++$notFound;
                    continue;
                }

                // Nem engedunk az API-val tetszoleges hosztrol fajlt letolttetni.
                $download = Http::timeout(24)->get($url);
                if (!$download->successful()) {
                    throw new \RuntimeException('Borito letoltesi HTTP-hiba: ' . $download->status());
                }
                $binary = $download->body();
                if (strlen($binary) < 100 || strlen($binary) > 5_000_000) {
                    throw new \RuntimeException('Tul kicsi vagy tul nagy kepfajl');
                }
                $info = @getimagesizefromstring($binary);
                $mime = $info['mime'] ?? '';
                $extension = match ($mime) {
                    'image/jpeg' => 'jpg',
                    'image/png' => 'png',
                    'image/webp' => 'webp',
                    default => null,
                };
                if ($extension === null) {
                    throw new \RuntimeException('Nem tamogatott kepformatum');
                }

                $relative = "images/covers/{$game->id}.{$extension}";
                File::put(public_path($relative), $binary);
                $game->cover_image = $relative;
                $game->save();

                $this->info("[kesz] {$title} -> {$relative}");
                ++$ok;
                usleep(350_000);
            } catch (Throwable $exception) {
                $this->warn("[hiba] {$title}: {$exception->getMessage()}");
                $problems[] = [$game->id, $title, $exception->getMessage()];
                ++$notFound;
            }
        }

        if ($problems) {
            $report = storage_path('app/cover-import-report.csv');
            File::ensureDirectoryExists(dirname($report));
            $fp = fopen($report, 'wb');
            if ($fp !== false) {
                fputcsv($fp, ['id', 'title', 'reason']);
                foreach ($problems as $row) {
                    fputcsv($fp, $row);
                }
                fclose($fp);
                $this->line('Nem sikerult talalatok: storage/app/cover-import-report.csv');
            }
        }

        $this->newLine();
        $this->info("Feldolgozott jatekok: {$games->count()}; uj boritok: {$ok}; mar meglévok: {$skipped}; hianyzok/hibasak: {$notFound}.");
        return self::SUCCESS;
    }

    private function normalize(string $name): string
    {
        $name = mb_strtolower(Str::ascii($name), 'UTF-8');
        return preg_replace('/[^a-z0-9]+/', '', $name) ?? '';
    }

    private function chooseGame(array $matches, ?int $year): ?array
    {
        if (!$matches) {
            return null;
        }
        if ($year !== null) {
            foreach ($matches as $match) {
                $date = $match['release_date'] ?? null;
                if (is_numeric($date) && (int) $date > 0 && (int) gmdate('Y', (int) $date) === $year) {
                    return $match;
                }
            }
            // Ha az adatbazis egyetlen talalatot sem latott el evvel, a pontos cim eleg.
            $unknownYears = array_values(array_filter($matches, fn ($match) => empty($match['release_date'])));
            if (count($unknownYears) === 1) {
                return $unknownYears[0];
            }
            return null;
        }
        return count($matches) === 1 ? $matches[0] : null;
    }

    private function trustedImageUrl(string $url): bool
    {
        $parts = parse_url($url);
        if (!is_array($parts) || strtolower($parts['scheme'] ?? '') !== 'https') {
            return false;
        }
        $host = strtolower($parts['host'] ?? '');
        return $host === 'steamgriddb.com' || str_ends_with($host, '.steamgriddb.com');
    }
}
