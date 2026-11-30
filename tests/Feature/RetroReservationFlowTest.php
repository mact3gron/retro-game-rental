<?php

namespace Tests\Feature;

use App\Models\User;
use App\Services\RetroInventory;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\DB;
use Illuminate\Validation\ValidationException;
use Tests\TestCase;

/** Csak külön sqlite tesztadatbázison futtatható. Éles MySQL-en SOHA! */
class RetroReservationFlowTest extends TestCase
{
    use RefreshDatabase;

    protected function setUp(): void
    {
        // A RefreshDatabase mar a parent::setUp() alatt futhat, ezert ELOBB ellenorzunk.
        $driver = $_SERVER['DB_CONNECTION'] ?? $_ENV['DB_CONNECTION'] ?? getenv('DB_CONNECTION');
        if ($driver !== 'sqlite' || is_file(dirname(__DIR__, 2) . '/bootstrap/cache/config.php')) {
            throw new \RuntimeException('BIZTONSAGI STOP: a teszt elott SQLite es nem-cache-elt konfig kell.');
        }
        parent::setUp();
        if (DB::getDefaultConnection() !== 'sqlite') {
            throw new \RuntimeException('BIZTONSÁGI STOP: csak SQLite tesztadatbázis használható.');
        }
    }

    private function game(): int
    {
        return (int) DB::table('games')->insertGetId([
            'title' => 'Teszt Retro', 'genre' => 'Kaland', 'platform' => 'PC',
            'is_available' => true, 'is_active' => true,
            'created_at' => now(), 'updated_at' => now(),
        ]);
    }

    public function test_reservation_collect_return_restores_free_state(): void
    {
        $user = User::factory()->create();
        $gameId = $this->game();
        $reservation = RetroInventory::reserve((int) $user->id, $gameId);
        $this->assertSame('reserved', RetroInventory::statuses([$gameId])[$gameId]['status']);
        $loan = RetroInventory::collect($reservation);
        $this->assertSame('borrowed', RetroInventory::statuses([$gameId])[$gameId]['status']);
        $this->assertDatabaseHas('loans', ['id' => $loan, 'reservation_id' => $reservation]);
        $this->assertTrue(RetroInventory::returnLoan($loan));
        $this->assertSame('available', RetroInventory::statuses([$gameId])[$gameId]['status']);
    }

    public function test_cannot_book_the_same_disc_twice(): void
    {
        $one = User::factory()->create();
        $two = User::factory()->create();
        $gameId = $this->game();
        RetroInventory::reserve((int) $one->id, $gameId);
        $this->expectException(ValidationException::class);
        RetroInventory::reserve((int) $two->id, $gameId);
    }

    public function test_cancelling_frees_the_disc(): void
    {
        $user = User::factory()->create();
        $gameId = $this->game();
        $reservation = RetroInventory::reserve((int) $user->id, $gameId);
        $this->assertTrue(RetroInventory::cancel($reservation, (int) $user->id));
        $this->assertSame('available', RetroInventory::statuses([$gameId])[$gameId]['status']);
    }

    public function test_inactive_game_cannot_be_reserved_and_history_remains(): void
    {
        $user = User::factory()->create();
        $gameId = $this->game();
        $reservation = RetroInventory::reserve((int) $user->id, $gameId);
        RetroInventory::setActive($gameId, false, 'Sérült lemez');
        $this->assertSame('inactive', RetroInventory::statuses([$gameId])[$gameId]['status']);
        $this->assertDatabaseHas('reservations', ['id' => $reservation, 'status' => 'cancelled']);
        $this->expectException(ValidationException::class);
        RetroInventory::reserve((int) $user->id, $gameId);
    }

    public function test_expired_reservation_returns_to_catalogue(): void
    {
        $user = User::factory()->create();
        $gameId = $this->game();
        $reservation = RetroInventory::reserve((int) $user->id, $gameId);
        DB::table('reservations')->where('id', $reservation)->update(['expires_at' => now()->subMinute()]);
        RetroInventory::expireDue();
        $this->assertSame('available', RetroInventory::statuses([$gameId])[$gameId]['status']);
        $this->assertDatabaseHas('reservations', ['id' => $reservation, 'status' => 'expired']);
    }
}
