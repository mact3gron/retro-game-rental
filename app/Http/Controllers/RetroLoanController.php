<?php

namespace App\Http\Controllers;

use App\Models\Game;
use Illuminate\Http\RedirectResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;
use Illuminate\Validation\ValidationException;
use Illuminate\View\View;

class RetroLoanController extends Controller
{
    public function index(Request $request): View
    {
        $loans = DB::table('loans')
            ->join('games', 'games.id', '=', 'loans.game_id')
            ->where('loans.user_id', $request->user()->id)
            ->select('loans.*', 'games.title', 'games.genre')
            ->orderByDesc('loans.borrowed_at')
            ->paginate(20);

        return view('loans.index', ['loans' => $loans]);
    }

    public function store(Request $request, Game $game): RedirectResponse
    {
        // A feltételes UPDATE atomikus: két egyidejű kérés nem kölcsönözheti ki ugyanazt a játékot.
        DB::transaction(function () use ($game, $request): void {
            $updated = DB::table('games')->where('id', $game->id)
                ->where('is_available', true)
                ->update(['is_available' => false, 'updated_at' => now()]);

            if ($updated !== 1) {
                throw ValidationException::withMessages([
                    'game' => 'Ez a játék jelenleg nem kölcsönözhető.',
                ]);
            }

            DB::table('loans')->insert([
                'user_id' => $request->user()->id,
                'game_id' => $game->id,
                'borrowed_at' => now(),
                'returned_at' => null,
                'created_at' => now(),
                'updated_at' => now(),
            ]);
        }, 3);

        return redirect()->route('loans.index')->with('message', 'A kölcsönzés sikeresen rögzítve.');
    }
}
