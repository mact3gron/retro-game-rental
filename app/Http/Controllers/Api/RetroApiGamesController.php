<?php

namespace App\Http\Controllers\Api;

use App\Http\Controllers\Controller;
use App\Services\RetroInventory;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;

class RetroApiGamesController extends Controller
{
    /**
     * Összes játékot érintő, szerveroldali rendezés és kombinálható szűrés.
     * A kapott rendezési oszlop csak fehérlistából kerülhet be SQL-kifejezésbe.
     */
    public function index(Request $request): JsonResponse
    {
        RetroInventory::expireDue();
        $filters = $request->validate([
            'search' => ['nullable', 'string', 'max:120'],
            'genre' => ['nullable', 'string', 'max:80'],
            'platform' => ['nullable', 'string', 'max:80'],
            'publisher' => ['nullable', 'string', 'max:80'],
            'year' => ['nullable', 'integer', 'between:1970,2100'],
            'year_from' => ['nullable', 'integer', 'between:1970,2100'],
            'year_to' => ['nullable', 'integer', 'between:1970,2100'],
            'status' => ['nullable', 'in:available,reserved,borrowed,inactive'],
            'sort' => ['nullable', 'in:id,title,genre,platform,year,status'],
            'direction' => ['nullable', 'in:asc,desc'],
            'page' => ['nullable', 'integer', 'min:1'],
            'per_page' => ['nullable', 'integer', 'min:1', 'max:50'],
        ]);

        $query = DB::table('games')->select([
            'id', 'title', 'genre', 'platform', 'release_year',
            'publisher', 'description', 'minimum_requirements', 'steam_url', 'is_available', 'is_active',
        ]);

        $search = trim((string) ($filters['search'] ?? ''));
        if ($search !== '') {
            $query->where('title', 'like', '%' . $search . '%');
        }
        foreach (['genre', 'platform', 'publisher'] as $field) {
            $value = trim((string) ($filters[$field] ?? ''));
            if ($value !== '') {
                $query->where($field, 'like', '%' . $value . '%');
            }
        }
        if (isset($filters['year'])) {
            $query->where('release_year', (int) $filters['year']);
        }
        if (isset($filters['year_from'])) {
            $query->where('release_year', '>=', (int) $filters['year_from']);
        }
        if (isset($filters['year_to'])) {
            $query->where('release_year', '<=', (int) $filters['year_to']);
        }

        // Az állapotot ugyanazokból a tényekből számoljuk, mint a RetroInventory::statuses.
        $activeLoan = static function ($sub): void {
            $sub->selectRaw('1')->from('loans')
                ->whereColumn('loans.game_id', 'games.id')
                ->whereNull('loans.returned_at');
        };
        $pendingReservation = static function ($sub): void {
            $sub->selectRaw('1')->from('reservations')
                ->whereColumn('reservations.game_id', 'games.id')
                ->where('reservations.status', 'pending')
                ->where('reservations.expires_at', '>', now());
        };
        switch ($filters['status'] ?? '') {
            case 'inactive':
                $query->where('is_active', false);
                break;
            case 'borrowed':
                $query->where('is_active', true)->whereExists($activeLoan);
                break;
            case 'reserved':
                $query->where('is_active', true)->whereNotExists($activeLoan)
                    ->whereExists($pendingReservation);
                break;
            case 'available':
                $query->where('is_active', true)->whereNotExists($activeLoan)
                    ->whereNotExists($pendingReservation);
                break;
        }

        $sortColumns = [
            'id' => 'games.id', 'title' => 'games.title',
            'genre' => 'games.genre', 'platform' => 'games.platform',
            'year' => 'games.release_year',
        ];
        $sort = $filters['sort'] ?? 'title';
        $direction = $filters['direction'] ?? 'asc';
        if ($sort === 'status') {
            // Az SQL státusz-sorrendje: inaktív, kikölcsönözve, lefoglalva, foglalható.
            // A CURRENT_TIMESTAMP itt csak a még érvényes foglalásokat veszi figyelembe.
            $order = "CASE WHEN games.is_active = 0 THEN 0 "
                . "WHEN EXISTS (SELECT 1 FROM loans l WHERE l.game_id = games.id AND l.returned_at IS NULL) THEN 1 "
                . "WHEN EXISTS (SELECT 1 FROM reservations r WHERE r.game_id = games.id "
                . "AND r.status = 'pending' AND r.expires_at > ?) THEN 2 "
                . "ELSE 3 END";
            $query->orderByRaw($order . ' ' . $direction, [now()->format('Y-m-d H:i:s')]);
        } else {
            $query->orderBy($sortColumns[$sort], $direction);
        }
        $page = $query->orderBy('games.id')->paginate((int) ($filters['per_page'] ?? 20));
        $states = RetroInventory::statuses(collect($page->items())->pluck('id')->all());
        $page->through(fn ($row) => $this->gamePayload($row, $states[$row->id] ?? null));

        return response()->json($page);
    }

    public function show(int $game): JsonResponse
    {
        RetroInventory::expireDue();
        $row = DB::table('games')->where('id', $game)->first([
            'id', 'title', 'genre', 'platform', 'release_year',
            'publisher', 'description', 'minimum_requirements', 'steam_url', 'is_available', 'is_active',
        ]);

        if (! $row) {
            return response()->json(['message' => 'A játék nem található.'], 404);
        }

        $state = RetroInventory::statuses([(int) $row->id])[(int) $row->id] ?? null;
        return response()->json(['data' => $this->gamePayload($row, $state)]);
    }

    private function gamePayload(object $game, ?array $state = null): array
    {
        return [
            'id' => (int) $game->id,
            'title' => $game->title,
            'genre' => $game->genre,
            'platform' => $game->platform,
            'release_year' => $game->release_year === null ? null : (int) $game->release_year,
            'publisher' => $game->publisher,
            'description' => $game->description,
            'minimum_requirements' => $game->minimum_requirements,
            'steam_url' => $game->steam_url,
            'is_available' => $state['is_available'] ?? (bool) $game->is_available,
            'is_active' => (bool) $game->is_active,
            'status' => $state['status'] ?? 'available',
            'availability_text' => $state['status_text'] ?? 'Elérhető',
        ];
    }
}
