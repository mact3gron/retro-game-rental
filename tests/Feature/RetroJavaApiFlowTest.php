<?php

namespace Tests\Feature;

use App\Models\User;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\DB;
use Tests\TestCase;

/** KIZÁRÓLAG SQLite memóriabeli teszt DB-vel indítsd (phpunit.xml). */
class RetroJavaApiFlowTest extends TestCase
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
            throw new \RuntimeException('BIZTONSÁGI STOP: API-teszt csak SQLite tesztadatbázissal futhat.');
        }
        DB::table('site_settings')->where('key', 'public_enabled')->update(['value' => '1']);
    }

    private function disc(): int
    {
        return (int) DB::table('games')->insertGetId([
            'title' => 'Retro tesztlemez', 'platform' => 'PC',
            'is_available' => true, 'is_active' => true,
            'created_at' => now(), 'updated_at' => now(),
        ]);
    }

    private function bearer(User $user, bool $admin): string
    {
        $endpoint = $admin ? '/api/admin/login' : '/api/login';
        return (string) $this->postJson($endpoint, [
            'email' => $user->email, 'password' => 'RetroTeszt2026!'
        ])->assertOk()->json('token');
    }

    public function test_player_reserves_admin_collects_and_returns(): void
    {
        $player = User::factory()->create(['is_admin' => false, 'password' => 'RetroTeszt2026!']);
        $admin = User::factory()->create(['is_admin' => true, 'password' => 'RetroTeszt2026!']);
        $game = $this->disc();
        $playerToken = $this->bearer($player, false);
        $reservation = $this->withToken($playerToken)
            ->postJson("/api/games/{$game}/reserve", [])->assertCreated()->json('reservation_id');
        $this->assertNotNull($reservation);
        $this->withToken($playerToken)
            ->postJson("/api/games/{$game}/reserve", [])->assertUnprocessable();

        $adminToken = $this->bearer($admin, true);
        $loan = $this->withToken($adminToken)
            ->postJson("/api/admin/reservations/{$reservation}/collect", [])->assertOk()->json('loan_id');
        $this->withToken($adminToken)
            ->postJson("/api/admin/loans/{$loan}/return", [])->assertOk();
        $this->assertDatabaseHas('games', ['id' => $game, 'is_available' => true]);
        $this->assertDatabaseHas('reservations', ['id' => $reservation, 'status' => 'collected']);
    }

    public function test_game_inactivation_closes_pending_reservation_and_keeps_history(): void
    {
        $player = User::factory()->create(['is_admin' => false, 'password' => 'RetroTeszt2026!']);
        $admin = User::factory()->create(['is_admin' => true, 'password' => 'RetroTeszt2026!']);
        $game = $this->disc();
        $reservation = $this->withToken($this->bearer($player, false))
            ->postJson("/api/games/{$game}/reserve", [])->assertCreated()->json('reservation_id');
        $adminToken = $this->bearer($admin, true);
        $this->withToken($adminToken)
            ->patchJson("/api/admin/games/{$game}/active", [
                'is_active' => false, 'reason' => 'Sérült floppy',
            ])->assertOk();
        $this->assertDatabaseHas('reservations', ['id' => $reservation, 'status' => 'cancelled']);
        $this->assertDatabaseHas('games', [
            'id' => $game, 'is_active' => false, 'is_available' => false,
        ]);
        $this->withToken($adminToken)->getJson("/api/games/{$game}")
            ->assertOk()->assertJsonPath('data.status', 'inactive');
    }

    public function test_admin_catalogue_still_works_when_public_site_is_closed(): void
    {
        $admin = User::factory()->create(['is_admin' => true, 'password' => 'RetroTeszt2026!']);
        $gameId = $this->disc();
        $adminToken = $this->bearer($admin, true);
        $this->withToken($adminToken)
            ->patchJson('/api/admin/site', ['public_enabled' => false])
            ->assertOk()->assertJsonPath('public_enabled', false);
        $this->getJson('/api/games')->assertStatus(503);
        $this->withToken($adminToken)->getJson('/api/admin/games')
            ->assertOk()->assertJsonFragment(['title' => 'Retro tesztlemez']);
        $this->withToken($adminToken)->getJson("/api/admin/games/{$gameId}")
            ->assertOk()->assertJsonPath('data.id', $gameId);
        $this->getJson('/api/ping')->assertOk()
            ->assertJsonPath('service', 'retro-game-api')
            ->assertJsonPath('public_enabled', false);
    }

    public function test_player_cannot_use_admin_endpoints(): void
    {
        $player = User::factory()->create(['is_admin' => false, 'password' => 'RetroTeszt2026!']);
        $playerToken = $this->bearer($player, false);
        $this->withToken($playerToken)->getJson('/api/admin/users')->assertForbidden();
    }
}
