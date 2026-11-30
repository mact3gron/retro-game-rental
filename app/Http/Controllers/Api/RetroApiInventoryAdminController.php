<?php

namespace App\Http\Controllers\Api;

use App\Http\Controllers\Controller;
use App\Models\Game;
use App\Services\RetroInventory;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Schema;
use Illuminate\Database\QueryException;

/** Csak EnsureRetroApiAdmin middleware és műveletenkénti tokenjog alapján érhető el. */
class RetroApiInventoryAdminController extends Controller
{
    private function permit(Request $request, string $ability): void
    {
        abort_unless($request->user()->tokenCan($ability), 403, 'Ehhez az adminművelethez nincs jogosultság.');
    }

    public function reservations(Request $request): JsonResponse
    {
        $this->permit($request, 'admin:reservations:read');
        RetroInventory::expireDue();
        $rows = DB::table('reservations')
            ->join('games', 'games.id', '=', 'reservations.game_id')
            ->join('users', 'users.id', '=', 'reservations.user_id')
            ->orderByRaw("CASE WHEN reservations.status = 'pending' THEN 0 ELSE 1 END")
            ->orderByDesc('reservations.reserved_at')
            ->paginate(40, [
                'reservations.id', 'reservations.game_id', 'games.title as game_title',
                'users.name as player_name', 'users.email as player_email',
                'reservations.status', 'reservations.reserved_at',
                'reservations.expires_at', 'reservations.collected_at',
            ]);
        return response()->json($rows)->header('Cache-Control', 'no-store, private');
    }

    public function collect(Request $request, int $reservation): JsonResponse
    {
        $this->permit($request, 'admin:reservations:manage');
        $loanId = RetroInventory::collect($reservation);
        return response()->json(['message' => 'A lemez átvétele rögzítve. A kölcsönzés aktív.', 'loan_id' => $loanId]);
    }

    public function cancelReservation(Request $request, int $reservation): JsonResponse
    {
        $this->permit($request, 'admin:reservations:manage');
        if (! RetroInventory::cancel($reservation)) {
            return response()->json(['message' => 'A foglalás már lezárt vagy nem található.'], 409);
        }
        return response()->json(['message' => 'Foglalás törölve. A játék ismét foglalható, ha aktív.']);
    }

    public function returnLoan(Request $request, int $loan): JsonResponse
    {
        $this->permit($request, 'admin:loans:manage');
        if (! RetroInventory::returnLoan($loan)) {
            return response()->json(['message' => 'A kölcsönzés már lezárt vagy nem található.'], 409);
        }
        return response()->json(['message' => 'Visszahozás rögzítve.']);
    }

    public function updateGame(Request $request, Game $game): JsonResponse
    {
        $this->permit($request, 'admin:games:update');
        $data = $request->validate([
            'title' => ['required', 'string', 'max:255'],
            'genre' => ['nullable', 'string', 'max:255'],
            'platform' => ['nullable', 'string', 'max:255'],
            'release_year' => ['nullable', 'integer', 'between:1970,2100'],
            'publisher' => ['nullable', 'string', 'max:255'],
            'description' => ['nullable', 'string', 'max:3000'],
            'minimum_requirements' => ['nullable', 'string', 'max:3000'],
            'steam_url' => ['nullable', 'url', 'max:2048', 'regex:/\Ahttps:\/\/(?:store\.steampowered\.com|help\.steampowered\.com|(?:www\.)?steamdb\.info)(?::443)?(?:[\/\?#]|$)/i'],
        ]);
        $game->forceFill($data)->save();
        return response()->json(['message' => 'Játék adatai módosítva.',
            'data' => ['id' => $game->id, 'title' => $game->title]]);
    }

    public function setActive(Request $request, Game $game): JsonResponse
    {
        $this->permit($request, 'admin:games:update');
        $data = $request->validate([
            'is_active' => ['required', 'boolean'],
            'reason' => ['nullable', 'string', 'max:255', 'required_if:is_active,false'],
        ]);
        RetroInventory::setActive((int) $game->id, (bool) $data['is_active'], $data['reason'] ?? null);
        return response()->json(['message' => $data['is_active']
            ? 'A játék ismét aktív.' : 'A játék inaktiválva. A nyitott foglalásokat lezártuk.']);
    }

    /**
     * Valódi CRUD Delete: kizárólag üzleti és egyéb játékkapcsolatok nélküli rekord.
     * A korábbi DELETE /games/{game} végpont kompatibilitási okból inaktiválás marad.
     */
    public function permanentlyDeleteGame(Request $request, Game $game): JsonResponse
    {
        $this->permit($request, 'admin:games:delete');
        $data = $request->validate([
            'confirmation' => ['required', 'string', 'max:40'],
        ]);
        if ($data['confirmation'] !== 'DELETE') {
            return response()->json([
                'message' => 'A végleges törlés megerősítéséhez pontosan ezt írd be: DELETE',
            ], 422);
        }

        try {
            $result = DB::transaction(function () use ($game): array {
                // A game-sor zárolása a párhuzamos foglalások létrehozását is kizárja.
                $locked = DB::table('games')->where('id', $game->id)->lockForUpdate()->first();
                if (! $locked) return ['status' => 404, 'message' => 'A játék már nem található.'];

                // Az összes múltbeli előzmény számít, nem csak a nyitottak.
                if (DB::table('reservations')->where('game_id', $game->id)->exists()
                    || DB::table('loans')->where('game_id', $game->id)->exists()) {
                    return ['status' => 409, 'message' =>
                        'A játékhoz foglalási vagy kölcsönzési előzmény tartozik. Használd az inaktiválást!'];
                }

                // Más kapcsolódó rekordot (pl. kedvenc, értékelés) sem törlünk észrevétlenül.
                // A sémaellenőrzés a teszt SQLite és az éles MySQL kapcsolaton is működik.
                // Laravel 12: a táblanevek alapból séma-előtagosak; csak az aktuális adatbázist vizsgáljuk.
                $schemaName = DB::connection()->getDriverName() === 'sqlite'
                    ? 'main' : DB::connection()->getDatabaseName();
                foreach (Schema::getTableListing(schema: $schemaName, schemaQualified: false) as $table) {
                    if (in_array($table, ['games', 'reservations', 'loans'], true)) continue;
                    if (Schema::hasColumn($table, 'game_id')
                        && DB::table($table)->where('game_id', $game->id)->exists()) {
                        return ['status' => 409, 'message' =>
                            'A játékhoz más kapcsolódó adat is tartozik (' . $table
                            . '). Biztonsági okból csak az inaktiválás engedélyezett.'];
                    }
                }

                DB::table('games')->where('id', $game->id)->delete();
                return ['status' => 200, 'message' => 'A játék véglegesen törölve.', 'deleted_id' => (int) $game->id];
            }, 3);
        } catch (QueryException $exception) {
            // Más, sémában definiált idegen kulcsok megléte esetén is maradjon ép az adatbázis.
            $sqlState = (string) $exception->getCode();
            $driverCode = (int) ($exception->errorInfo[1] ?? 0);
            if (in_array($sqlState, ['23000', '23503'], true)
                || in_array($driverCode, [19, 1451], true)) {
                return response()->json([
                    'message' => 'Kapcsolódó adat miatt a játék nem törölhető. Használd az inaktiválást!',
                ], 409)->header('Cache-Control', 'no-store');
            }
            throw $exception;
        }

        return response()->json(array_diff_key($result, ['status' => true]), $result['status'])
            ->header('Cache-Control', 'no-store');
    }

    public function removeGame(Request $request, Game $game): JsonResponse
    {
        $this->permit($request, 'admin:games:update');
        // A fizikai törlés elveszítené a referenciákat; helyette inaktiválás.
        RetroInventory::setActive((int) $game->id, false, 'Adminisztrátori kivonás a nyilvántartásból');
        return response()->json(['message' => 'A játék inaktiválva; az előzmények megmaradtak.']);
    }
}
