<?php

namespace App\Http\Controllers\Api;

use App\Http\Controllers\Controller;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;
use Illuminate\Validation\ValidationException;

class RetroApiLoansController extends Controller
{
    public function index(Request $request): JsonResponse
    {
        if (! $request->user()->tokenCan('loans:read')) {
            return response()->json(['message' => 'Nincs jogosultságod a kölcsönzések olvasására.'], 403);
        }
        $loans = DB::table('loans')
            ->join('games', 'games.id', '=', 'loans.game_id')
            ->where('loans.user_id', $request->user()->id)
            ->select('loans.id', 'loans.game_id', 'games.title',
                'loans.borrowed_at', 'loans.returned_at')
            ->orderByDesc('loans.borrowed_at')
            ->limit(100)->get();

        return response()->json(['data' => $loans->map(fn ($loan) => [
            'id' => (int) $loan->id,
            'game_id' => (int) $loan->game_id,
            'game_title' => $loan->title,
            'borrowed_at' => $loan->borrowed_at,
            'returned_at' => $loan->returned_at,
            'status' => $loan->returned_at ? 'Visszahozva' : 'Aktív',
        ])->all()]);
    }

    public function store(Request $request, int $game): JsonResponse
    {
        if (! $request->user()->tokenCan('loans:create')) {
            return response()->json(['message' => 'Nincs jogosultságod kölcsönzés létrehozására.'], 403);
        }
        $loanId = DB::transaction(function () use ($request, $game): int {
            // Ugyanaz az atomikus feltételes UPDATE, mint a webes kölcsönzésnél.
            $updated = DB::table('games')->where('id', $game)
                ->where('is_available', true)
                ->update(['is_available' => false, 'updated_at' => now()]);

            if ($updated !== 1) {
                throw ValidationException::withMessages([
                    'game' => 'A játék nem található vagy már ki van kölcsönözve.',
                ]);
            }

            return (int) DB::table('loans')->insertGetId([
                'user_id' => $request->user()->id,
                'game_id' => $game,
                'borrowed_at' => now(),
                'returned_at' => null,
                'created_at' => now(),
                'updated_at' => now(),
            ]);
        }, 3);

        return response()->json([
            'message' => 'A kölcsönzés sikeresen rögzítve.',
            'loan_id' => $loanId,
        ], 201);
    }
}
