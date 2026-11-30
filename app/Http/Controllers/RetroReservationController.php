<?php

namespace App\Http\Controllers;

use App\Models\Game;
use App\Services\RetroInventory;
use Illuminate\Http\RedirectResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;
use Illuminate\Validation\ValidationException;
use Illuminate\View\View;

class RetroReservationController extends Controller
{
    public function index(Request $request): View|RedirectResponse
    {
        // A régi /foglalasaim URL-ről az admin a teljes foglaláslistára kerüljön.
        // A normál játékos továbbra is csak a saját foglalásait láthatja.
        $user = $request->user();
        if ($user && $user->is_admin && ! $user->is_suspended && ! $user->is_deleted) {
            return redirect()->route('retro.admin.reservations.index');
        }
        $this->requirePlayer($request);
        RetroInventory::expireDue();
        $reservations = DB::table('reservations')
            ->join('games', 'games.id', '=', 'reservations.game_id')
            ->where('reservations.user_id', $request->user()->id)
            ->select('reservations.*', 'games.title', 'games.genre')
            ->orderByDesc('reservations.reserved_at')->paginate(20);
        return view('reservations.index', compact('reservations'));
    }

    public function store(Request $request, Game $game): RedirectResponse
    {
        $this->requirePlayer($request);
        RetroInventory::reserve((int) $request->user()->id, (int) $game->id);
        return redirect()->route('reservations.index')
            ->with('message', 'Sikeres foglalás! A játék átvételére 48 órád van.');
    }

    public function cancel(Request $request, int $reservation): RedirectResponse
    {
        $this->requirePlayer($request);
        if (! RetroInventory::cancel($reservation, (int) $request->user()->id)) {
            throw ValidationException::withMessages([
                'reservation' => 'A foglalás nem található, vagy már nem mondható le.',
            ]);
        }
        return back()->with('message', 'A foglalást lemondtad.');
    }

    private function requirePlayer(Request $request): void
    {
        $user = $request->user();
        abort_unless($user && ! $user->is_admin && ! $user->is_suspended && ! $user->is_deleted, 403);
    }
}
