<?php

namespace App\Http\Controllers\Api;

use App\Http\Controllers\Controller;
use App\Services\RetroInventory;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;
use Illuminate\Validation\ValidationException;

class RetroApiReservationsController extends Controller
{
    public function index(Request $request): JsonResponse
    {
        if (! $request->user()->tokenCan('loans:read')) {
            return response()->json(['message' => 'Nincs jogosultságod.'], 403);
        }
        RetroInventory::expireDue();
        $reservations = DB::table('reservations')->join('games', 'games.id', '=', 'reservations.game_id')
            ->where('reservations.user_id', $request->user()->id)
            ->orderByDesc('reservations.reserved_at')->limit(100)
            ->get(['reservations.id', 'reservations.game_id', 'games.title as game_title',
                'reservations.status', 'reservations.reserved_at', 'reservations.expires_at',
                'reservations.collected_at', 'reservations.cancelled_at']);
        return response()->json(['data' => $reservations])->header('Cache-Control', 'no-store');
    }

    public function store(Request $request, int $game): JsonResponse
    {
        if (! $request->user()->tokenCan('loans:create')) {
            return response()->json(['message' => 'Nincs jogosultságod foglalni.'], 403);
        }
        $id = RetroInventory::reserve((int) $request->user()->id, $game);
        return response()->json([
            'message' => 'A játék sikeresen lefoglalva. Átvétel 48 órán belül.',
            'reservation_id' => $id, 'status' => 'reserved',
        ], 201)->header('Cache-Control', 'no-store');
    }

    public function cancel(Request $request, int $reservation): JsonResponse
    {
        if (! $request->user()->tokenCan('loans:create')) {
            return response()->json(['message' => 'Nincs jogosultságod.'], 403);
        }
        if (! RetroInventory::cancel($reservation, (int) $request->user()->id)) {
            throw ValidationException::withMessages(['reservation' => 'A foglalás nem mondható le.']);
        }
        return response()->json(['message' => 'Foglalás lemondva.']);
    }
}
