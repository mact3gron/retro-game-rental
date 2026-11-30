<?php

namespace App\Services;

use Illuminate\Support\Facades\DB;
use Illuminate\Validation\ValidationException;

/**
 * Központi üzleti szabályok: egyetlen fizikai példány / játék.
 * Minden állapotváltás a games sorának zárolása mellett, tranzakcióban történik.
 */
final class RetroInventory
{
    public const HOLD_HOURS = 48;

    public static function expireDue(int $limit = 80): void
    {
        $gameIds = DB::table('reservations')
            ->where('status', 'pending')->where('expires_at', '<=', now())
            ->orderBy('expires_at')->limit($limit)->pluck('game_id')->unique();
        foreach ($gameIds as $gameId) {
            DB::transaction(function () use ($gameId): void {
                $game = DB::table('games')->where('id', $gameId)->lockForUpdate()->first();
                if ($game) {
                    self::expireForLockedGame((int) $gameId);
                    self::syncForLockedGame($game);
                }
            }, 3);
        }
    }

    private static function expireForLockedGame(int $gameId): void
    {
        DB::table('reservations')->where('game_id', $gameId)
            ->where('status', 'pending')->where('expires_at', '<=', now())
            ->update(['status' => 'expired', 'updated_at' => now()]);
    }

    private static function hasPending(int $gameId): bool
    {
        return DB::table('reservations')->where('game_id', $gameId)
            ->where('status', 'pending')->where('expires_at', '>', now())->exists();
    }

    private static function hasActiveLoan(int $gameId): bool
    {
        return DB::table('loans')->where('game_id', $gameId)
            ->whereNull('returned_at')->exists();
    }

    private static function syncForLockedGame(object $game): void
    {
        $free = (bool) $game->is_active
            && ! self::hasPending((int) $game->id)
            && ! self::hasActiveLoan((int) $game->id);
        DB::table('games')->where('id', $game->id)
            ->update(['is_available' => $free, 'updated_at' => now()]);
    }

    /** @return int A létrehozott foglalás ID-ja */
    public static function reserve(int $userId, int $gameId): int
    {
        return DB::transaction(function () use ($userId, $gameId): int {
            $game = DB::table('games')->where('id', $gameId)->lockForUpdate()->first();
            if (! $game || ! $game->is_active) {
                throw ValidationException::withMessages(['game' => 'A játék nem foglalható (nem található vagy inaktív).']);
            }
            self::expireForLockedGame($gameId);
            if (self::hasPending($gameId) || self::hasActiveLoan($gameId)) {
                throw ValidationException::withMessages(['game' => 'A játék jelenleg foglalt vagy kikölcsönzött.']);
            }
            // Az is_available összhangját újraszámoljuk, majd foglalásig zároljuk.
            $id = (int) DB::table('reservations')->insertGetId([
                'user_id' => $userId, 'game_id' => $gameId,
                'status' => 'pending', 'reserved_at' => now(),
                'expires_at' => now()->addHours(self::HOLD_HOURS),
                'created_at' => now(), 'updated_at' => now(),
            ]);
            DB::table('games')->where('id', $gameId)
                ->update(['is_available' => false, 'updated_at' => now()]);
            return $id;
        }, 3);
    }

    public static function cancel(int $reservationId, ?int $ownerId = null): bool
    {
        $row = DB::table('reservations')->where('id', $reservationId)->first(['game_id']);
        if (! $row) return false;
        return DB::transaction(function () use ($reservationId, $ownerId, $row): bool {
            $game = DB::table('games')->where('id', $row->game_id)->lockForUpdate()->first();
            $reservation = DB::table('reservations')->where('id', $reservationId)->lockForUpdate()->first();
            if (! $game || ! $reservation || $reservation->status !== 'pending'
                || ($ownerId !== null && (int) $reservation->user_id !== $ownerId)) return false;
            DB::table('reservations')->where('id', $reservationId)->update([
                'status' => 'cancelled', 'cancelled_at' => now(), 'updated_at' => now(),
            ]);
            self::syncForLockedGame($game);
            return true;
        }, 3);
    }

    /** Admin rögzíti a tényleges fizikai átvételt. */
    public static function collect(int $reservationId): int
    {
        $row = DB::table('reservations')->where('id', $reservationId)->first(['game_id']);
        if (! $row) throw ValidationException::withMessages(['reservation' => 'Nincs ilyen foglalás.']);
        return DB::transaction(function () use ($reservationId, $row): int {
            $game = DB::table('games')->where('id', $row->game_id)->lockForUpdate()->first();
            $reservation = DB::table('reservations')->where('id', $reservationId)->lockForUpdate()->first();
            if (! $game || ! $game->is_active || ! $reservation || $reservation->status !== 'pending'
                || \Carbon\Carbon::parse($reservation->expires_at)->isPast() || self::hasActiveLoan((int) $row->game_id)) {
                throw ValidationException::withMessages(['reservation' => 'A foglalás nem vehető át (lejárt, lezárt vagy a játék nem aktív).']);
            }
            $loanId = (int) DB::table('loans')->insertGetId([
                'user_id' => $reservation->user_id, 'game_id' => $reservation->game_id,
                'reservation_id' => $reservationId,
                'borrowed_at' => now(), 'returned_at' => null,
                'created_at' => now(), 'updated_at' => now(),
            ]);
            DB::table('reservations')->where('id', $reservationId)->update([
                'status' => 'collected', 'collected_at' => now(), 'updated_at' => now(),
            ]);
            DB::table('games')->where('id', $row->game_id)
                ->update(['is_available' => false, 'updated_at' => now()]);
            return $loanId;
        }, 3);
    }

    public static function returnLoan(int $loanId): bool
    {
        $row = DB::table('loans')->where('id', $loanId)->first(['game_id']);
        if (! $row) return false;
        return DB::transaction(function () use ($loanId, $row): bool {
            $game = DB::table('games')->where('id', $row->game_id)->lockForUpdate()->first();
            $loan = DB::table('loans')->where('id', $loanId)->lockForUpdate()->first();
            if (! $game || ! $loan || $loan->returned_at !== null) return false;
            DB::table('loans')->where('id', $loanId)->update([
                'returned_at' => now(), 'updated_at' => now(),
            ]);
            self::syncForLockedGame($game);
            return true;
        }, 3);
    }

    public static function setActive(int $gameId, bool $active, ?string $reason = null): void
    {
        DB::transaction(function () use ($gameId, $active, $reason): void {
            $game = DB::table('games')->where('id', $gameId)->lockForUpdate()->first();
            if (! $game) throw ValidationException::withMessages(['game' => 'Nincs ilyen játék.']);
            if (! $active) {
                // A folyamatban lévő foglalást töröljük, az előzményeket megőrizzük.
                DB::table('reservations')->where('game_id', $gameId)->where('status', 'pending')
                    ->update(['status' => 'cancelled', 'cancelled_at' => now(), 'updated_at' => now()]);
            }
            DB::table('games')->where('id', $gameId)->update([
                'is_active' => $active, 'inactive_reason' => $active ? null : $reason,
                'updated_at' => now(),
            ]);
            $game->is_active = $active;
            self::syncForLockedGame($game);
        }, 3);
    }

    /** @param array<int,int> $ids */
    public static function statuses(array $ids): array
    {
        $ids = array_values(array_unique(array_filter(array_map('intval', $ids), fn (int $x) => $x > 0)));
        if (! $ids) return [];
        $games = DB::table('games')->whereIn('id', $ids)->get(['id', 'is_active', 'is_available']);
        $pending = DB::table('reservations')->whereIn('game_id', $ids)
            ->where('status', 'pending')->where('expires_at', '>', now())->pluck('game_id')->flip();
        $borrowed = DB::table('loans')->whereIn('game_id', $ids)
            ->whereNull('returned_at')->pluck('game_id')->flip();
        $result = [];
        foreach ($games as $game) {
            $id = (int) $game->id;
            $status = ! $game->is_active ? 'inactive'
                : ($borrowed->has($id) ? 'borrowed'
                : ($pending->has($id) ? 'reserved' : 'available'));
            $result[$id] = [
                'id' => $id, 'status' => $status,
                'is_available' => $status === 'available',
                'status_text' => match ($status) {
                    'reserved' => 'Lefoglalva', 'borrowed' => 'Kikölcsönözve',
                    'inactive' => 'Inaktív', default => 'Foglalható',
                },
            ];
        }
        return $result;
    }
}
