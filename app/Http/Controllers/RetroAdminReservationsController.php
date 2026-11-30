<?php

namespace App\Http\Controllers;

use App\Models\Game;
use App\Services\RetroInventory;
use Illuminate\Http\RedirectResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;
use Illuminate\View\View;

/** Átmeneti adminoldal, amíg a teljes Java-vezérlőpult elkészül. */
class RetroAdminReservationsController extends Controller
{
    public function index(): View
    {
        RetroInventory::expireDue();
        $reservations = DB::table('reservations')
            ->join('games', 'games.id', '=', 'reservations.game_id')
            ->join('users', 'users.id', '=', 'reservations.user_id')
            ->orderByRaw("CASE WHEN reservations.status = 'pending' THEN 0 ELSE 1 END")
            ->orderByDesc('reservations.reserved_at')
            ->select('reservations.*', 'games.title', 'users.name', 'users.email')
            ->paginate(25);
        return view('admin.reservations.index', compact('reservations'));
    }

    public function collect(int $reservation): RedirectResponse
    {
        $id = RetroInventory::collect($reservation);
        return back()->with('message', 'Átvétel rögzítve, aktív kölcsönzés ID: '.$id);
    }

    public function cancel(int $reservation): RedirectResponse
    {
        $success = RetroInventory::cancel($reservation);
        return back()->with('message', $success ? 'Foglalás lemondva.' : 'A foglalás már lezárt.');
    }

    public function active(Request $request, Game $game): RedirectResponse
    {
        $data = $request->validate([
            'is_active' => ['required', 'boolean'],
            'reason' => ['nullable', 'string', 'max:255', 'required_if:is_active,false'],
        ]);
        RetroInventory::setActive((int) $game->id, (bool) $data['is_active'], $data['reason'] ?? null);
        return back()->with('message', (bool) $data['is_active'] ? 'Játék újra aktív.' : 'Játék inaktiválva.');
    }
}
