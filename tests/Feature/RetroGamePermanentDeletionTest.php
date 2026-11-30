<?php

namespace Tests\Feature;

use App\Models\User;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\DB;
use Laravel\Sanctum\Sanctum;
use Tests\TestCase;

/** Biztonsági stop: csak SQLite tesztadatbázisban futtatható. */
class RetroGamePermanentDeletionTest extends TestCase
{
    use RefreshDatabase;

    protected function setUp(): void
    {
        $driver = $_SERVER['DB_CONNECTION'] ?? $_ENV['DB_CONNECTION'] ?? getenv('DB_CONNECTION');
        if ($driver !== 'sqlite' || is_file(dirname(__DIR__, 2) . '/bootstrap/cache/config.php')) {
            throw new \RuntimeException('STOP: a tesztet csak SQLite-on, config-cache nélkül futtasd!');
        }
        parent::setUp();
        if (DB::getDefaultConnection() !== 'sqlite') {
            throw new \RuntimeException('STOP: nem SQLite adatbázis!');
        }
    }

    private function createGame(): int
    {
        return (int) DB::table('games')->insertGetId([
            'title' => 'Tesztre felvitt jatek', 'platform' => 'PC',
            'is_active' => true, 'is_available' => true,
            'created_at' => now(), 'updated_at' => now(),
        ]);
    }

    private function admin(array $abilities = ['admin:games:delete', 'admin:games:update']): void
    {
        Sanctum::actingAs(User::factory()->create(['is_admin' => true]), $abilities);
    }

    public function test_deletes_only_game_without_history(): void
    {
        $game = $this->createGame();
        $this->admin();
        $this->deleteJson("/api/admin/games/{$game}/permanent", [
            'confirmation' => 'DELETE',
        ])->assertOk()->assertJsonPath('deleted_id', $game);
        $this->assertDatabaseMissing('games', ['id' => $game]);
    }

    public function test_legacy_delete_is_still_safe_inactivation(): void
    {
        $game = $this->createGame();
        $this->admin();
        $this->deleteJson("/api/admin/games/{$game}", [])->assertOk();
        $this->assertDatabaseHas('games', ['id' => $game, 'is_active' => false]);
    }

    public function test_rejects_any_reservation_history_even_if_cancelled(): void
    {
        $game = $this->createGame();
        $player = User::factory()->create(['is_admin' => false]);
        DB::table('reservations')->insert([
            'game_id' => $game, 'user_id' => $player->id,
            'status' => 'cancelled', 'reserved_at' => now()->subDay(),
            'expires_at' => now()->addDay(), 'cancelled_at' => now(),
            'created_at' => now(), 'updated_at' => now(),
        ]);
        $this->admin();
        $this->deleteJson("/api/admin/games/{$game}/permanent", [
            'confirmation' => 'DELETE',
        ])->assertStatus(409);
        $this->assertDatabaseHas('games', ['id' => $game]);
    }

    public function test_rejects_returned_loan_history(): void
    {
        $game = $this->createGame();
        $player = User::factory()->create(['is_admin' => false]);
        DB::table('loans')->insert([
            'game_id' => $game, 'user_id' => $player->id,
            'borrowed_at' => now()->subDays(2), 'returned_at' => now(),
            'created_at' => now(), 'updated_at' => now(),
        ]);
        $this->admin();
        $this->deleteJson("/api/admin/games/{$game}/permanent", [
            'confirmation' => 'DELETE',
        ])->assertStatus(409);
        $this->assertDatabaseHas('games', ['id' => $game]);
    }

    public function test_delete_requires_separate_ability_and_exact_confirmation(): void
    {
        $game = $this->createGame();
        $this->admin(['admin:games:update']);
        $this->deleteJson("/api/admin/games/{$game}/permanent", [
            'confirmation' => 'DELETE',
        ])->assertForbidden();
        $this->admin();
        $this->deleteJson("/api/admin/games/{$game}/permanent", [
            'confirmation' => 'DELETE #123456',
        ])->assertUnprocessable();
        $this->assertDatabaseHas('games', ['id' => $game]);
    }

    public function test_delete_requires_the_exact_delete_word(): void
    {
        $game = $this->createGame();
        $this->admin();
        foreach (['', 'delete', 'DELETE #'.$game, 'DELET'] as $invalid) {
            $this->deleteJson("/api/admin/games/{$game}/permanent", [
                'confirmation' => $invalid,
            ])->assertUnprocessable();
            $this->assertDatabaseHas('games', ['id' => $game]);
        }
        $this->deleteJson("/api/admin/games/{$game}/permanent", [
            'confirmation' => 'DELETE',
        ])->assertOk()->assertJsonPath('deleted_id', $game);
    }

    public function test_normal_user_cannot_delete_even_with_token_ability(): void
    {
        $game = $this->createGame();
        Sanctum::actingAs(User::factory()->create(['is_admin' => false]), ['admin:games:delete']);
        $this->deleteJson("/api/admin/games/{$game}/permanent", [
            'confirmation' => 'DELETE',
        ])->assertForbidden();
    }
}
