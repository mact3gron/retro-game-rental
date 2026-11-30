<?php

namespace App\Http\Controllers;

use App\Models\Game;
use App\Services\RetroInventory;
use Illuminate\Http\RedirectResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;
use Illuminate\View\View;

class RetroAdminGamesController extends Controller
{
    public function index(Request $request): View
    {
        $query = Game::query();
        if ($request->filled('q')) {
            $query->where('title', 'like', '%' . trim((string) $request->query('q')) . '%');
        }
        return view('admin.games.index', [
            'games' => $query->orderBy('title')->paginate(25)->withQueryString(),
            'q' => (string) $request->query('q', ''),
        ]);
    }

    public function create(): View
    {
        return view('admin.games.form', ['game' => new Game()]);
    }

    public function store(Request $request): RedirectResponse
    {
        $data = $this->validated($request);
        $game = new Game();
        $game->forceFill($data + ['is_available' => true])->save();
        return redirect()->route('retro.admin.games.index')->with('message', 'A játék hozzáadva.');
    }

    public function edit(Game $game): View
    {
        return view('admin.games.form', ['game' => $game]);
    }

    public function update(Request $request, Game $game): RedirectResponse
    {
        $game->forceFill($this->validated($request))->save();
        return redirect()->route('retro.admin.games.index')->with('message', 'A játék adatai frissítve.');
    }

    public function destroy(Game $game): RedirectResponse
    {
        // A fizikai törlés helyett a lemez kivonása; a foglalási és kölcsönzési múlt megmarad.
        RetroInventory::setActive((int) $game->id, false, 'Adminisztrátori inaktiválás');
        return redirect()->route('retro.admin.games.index')
            ->with('message', 'A játék inaktiválva. Az előzmények megmaradtak.');
    }

    private function validated(Request $request): array
    {
        return $request->validate([
            'title' => ['required', 'string', 'max:255'],
            'genre' => ['nullable', 'string', 'max:255'],
            'platform' => ['nullable', 'string', 'max:255'],
            'release_year' => ['nullable', 'integer', 'between:1970,2100'],
            'publisher' => ['nullable', 'string', 'max:255'],
            'description' => ['nullable', 'string', 'max:3000'],
            'minimum_requirements' => ['nullable', 'string', 'max:3000'],
            'steam_url' => ['nullable', 'url', 'max:2048', 'regex:/\Ahttps:\/\/(?:store\.steampowered\.com|help\.steampowered\.com|(?:www\.)?steamdb\.info)(?::443)?(?:[\/\?#]|$)/i'],
        ]);
    }
}
