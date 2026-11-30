<?php

namespace App\Http\Controllers;

use App\Models\Game;
use App\Services\RetroInventory;
use Illuminate\Http\Request;
use Illuminate\View\View;

class GameController extends Controller
{
    public function index(Request $request): View
    {
        RetroInventory::expireDue();
        $term = trim((string) $request->query('q', ''));
        $genre = trim((string) $request->query('genre', ''));
        $platform = trim((string) $request->query('platform', ''));
        $year = trim((string) $request->query('year', ''));

        $query = Game::query();
        if ($term !== '') {
            $query->where('title', 'like', '%' . $term . '%');
        }
        if ($genre !== '') {
            $query->where('genre', $genre);
        }
        if ($platform !== '') {
            $query->where('platform', $platform);
        }
        if (preg_match('/^\d{4}$/', $year)) {
            $query->where('release_year', (int) $year);
        }

        // Ezek a játékok szerepelnek a látványterv bemutató kártyáin is.
        // Mindegyiket a valós games táblából olvassuk ki.
        $highlightTitles = [
            'Grand Theft Auto: San Andreas',
            'Need for Speed: Underground 2',
            'Warcraft III: Reign of Chaos',
            'The Elder Scrolls III: Morrowind',
            'Max Payne',
            'Age of Empires II: The Conquerors',
        ];
        $highlightsByTitle = Game::query()
            ->whereIn('title', $highlightTitles)
            ->get()
            ->keyBy('title');
        $highlights = collect($highlightTitles)
            ->map(fn (string $title) => $highlightsByTitle->get($title))
            ->filter()
            ->values();

        $gamesPage = $query->orderBy('title')->paginate(18)->withQueryString();
        $ids = $gamesPage->getCollection()->pluck('id')->merge($highlights->pluck('id'))->all();
        $statuses = RetroInventory::statuses($ids);

        return view('games.index', [
            'games' => $gamesPage,
            'statuses' => $statuses,
            'genres' => Game::query()->whereNotNull('genre')->where('genre', '<>', '')
                ->distinct()->orderBy('genre')->pluck('genre'),
            'platforms' => Game::query()->whereNotNull('platform')->where('platform', '<>', '')
                ->distinct()->orderBy('platform')->pluck('platform'),
            'years' => Game::query()->whereNotNull('release_year')
                ->distinct()->orderByDesc('release_year')->pluck('release_year'),
            'genreCounts' => Game::query()
                ->select('genre')->selectRaw('COUNT(*) as game_count')
                ->whereNotNull('genre')->where('genre', '<>', '')
                ->groupBy('genre')->orderByDesc('game_count')->limit(7)->get(),
            'total' => Game::count(),
            'featured' => $highlights->take(3),
            'highlights' => $highlights,
            'term' => $term,
            'selectedGenre' => $genre,
            'selectedPlatform' => $platform,
            'selectedYear' => $year,
        ]);
    }

    public function show(Game $game): View
    {
        RetroInventory::expireDue();
        return view('games.show', ['game' => $game,
            'retroStatus' => RetroInventory::statuses([(int) $game->id])[$game->id] ?? null]);
    }
}
