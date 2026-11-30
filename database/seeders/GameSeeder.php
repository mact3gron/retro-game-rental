<?php

namespace Database\Seeders;

use Illuminate\Database\Seeder;
use Illuminate\Support\Facades\DB;
use RuntimeException;

class GameSeeder extends Seeder
{
    public function run(): void
    {
        $path = database_path('seeders/retro_games_1000.csv');
        $handle = fopen($path, 'r');
        if ($handle === false) {
            throw new RuntimeException('Nem sikerült megnyitni a játéklistát: ' . $path);
        }

        try {
            $headers = fgetcsv($handle, 0, ',', '"', '');
            if ($headers === false) {
                throw new RuntimeException('A játéklista üres.');
            }
            $headers[0] = preg_replace('/^\xEF\xBB\xBF/', '', $headers[0]);

            $inserted = 0;
            $skipped = 0;
            while (($values = fgetcsv($handle, 0, ',', '"', '')) !== false) {
                if (count($values) !== count($headers)) {
                    throw new RuntimeException('Hibás CSV-sor (eltérő oszlopszám).');
                }
                $item = array_combine($headers, $values);
                $title = trim($item['title'] ?? '');
                if ($title === '') {
                    $skipped++;
                    continue;
                }

                // Újrafuttatáskor nem duplázunk, és nem módosítjuk a kölcsönzési állapotot.
                if (DB::table('games')->where('title', $title)->exists()) {
                    $skipped++;
                    continue;
                }

                $optional = static function (string $value): ?string {
                    $value = trim($value);
                    return $value === '' ? null : $value;
                };

                DB::table('games')->insert([
                    'title'                => $title,
                    'genre'                => $optional($item['genre'] ?? ''),
                    'platform'             => $optional($item['platform'] ?? ''),
                    'release_year'         => ($item['year'] ?? '') === '' ? null : (int) $item['year'],
                    'publisher'            => $optional($item['publisher'] ?? ''),
                    'description'          => $optional($item['description'] ?? ''),
                    'minimum_requirements' => $optional($item['minimum_requirements'] ?? ''),
                    'cover_image'          => $optional($item['cover_image'] ?? ''),
                    'is_available'         => ($item['is_available'] ?? '1') === '1',
                    'created_at'           => now(),
                    'updated_at'           => now(),
                ]);
                $inserted++;
            }

            $this->command?->info('Új játékok: ' . $inserted);
            $this->command?->info('Kihagyott sorok (már létezik vagy üres): ' . $skipped);
            $this->command?->info('Játékok összesen: ' . DB::table('games')->count());
        } finally {
            fclose($handle);
        }
    }
}
