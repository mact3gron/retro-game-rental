<?php

namespace Tests\Feature;

use App\Models\User;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\DB;
use Tests\TestCase;

/** Tests must ONLY use an in-memory SQLite database, never the user's real MySQL. */
class RetroLoginRateLimitTest extends TestCase
{
    use RefreshDatabase;

    protected function setUp(): void
    {
        $driver = $_SERVER['DB_CONNECTION'] ?? $_ENV['DB_CONNECTION'] ?? getenv('DB_CONNECTION');
        if ($driver !== 'sqlite' || is_file(dirname(__DIR__, 2).'/bootstrap/cache/config.php')) {
            throw new \RuntimeException('BIZTONSAGI STOP: API-teszt csak SQLite-val futhat.');
        }
        parent::setUp();
        if (DB::getDefaultConnection() !== 'sqlite') {
            throw new \RuntimeException('BIZTONSAGI STOP: nem SQLite adatbazis.');
        }
        DB::table('site_settings')->where('key', 'public_enabled')->update(['value' => '1']);
    }

    public function test_admin_successful_logins_are_not_limited_by_the_failed_login_counter(): void
    {
        $admin = User::factory()->create(['is_admin' => true, 'password' => 'StrongExamPassword#1']);
        for ($i = 0; $i < 9; $i++) {
            $response = $this->postJson('/api/admin/login', [
                'email' => $admin->email, 'password' => 'StrongExamPassword#1',
            ]);
            $response->assertOk();
        }
    }

    public function test_wrong_password_is_rate_limited_but_valid_password_still_logs_in(): void
    {
        $admin = User::factory()->create(['is_admin' => true, 'password' => 'StrongExamPassword#1']);
        for ($i = 0; $i < 6; $i++) {
            $this->postJson('/api/admin/login', [
                'email' => $admin->email, 'password' => 'WRONG',
            ])->assertUnauthorized();
        }
        // A hetedik hibas proba tiltasra fut.
        $blocked = $this->postJson('/api/admin/login', [
            'email' => $admin->email, 'password' => 'WRONG',
        ]);
        $blocked->assertStatus(429)->assertHeader('Retry-After');
        $this->assertGreaterThan(0, $blocked->json('retry_after'));

        // Ugyanakkor a helyes jelszo meg a tiltas alatt is mukodik.
        $this->postJson('/api/admin/login', [
            'email' => $admin->email, 'password' => 'StrongExamPassword#1',
        ])->assertOk();
        $this->postJson('/api/admin/login', [
            'email' => $admin->email, 'password' => 'StrongExamPassword#1',
        ])->assertOk();
    }

    public function test_player_correct_password_is_allowed_after_failed_login_limit(): void
    {
        $player = User::factory()->create(['is_admin' => false, 'password' => 'StrongExamPassword#1']);
        for ($i = 0; $i < 6; $i++) {
            $this->postJson('/api/login', [
                'email' => $player->email, 'password' => 'WRONG',
            ])->assertUnauthorized();
        }
        $this->postJson('/api/login', [
            'email' => $player->email, 'password' => 'WRONG',
        ])->assertStatus(429);
        $this->postJson('/api/login', [
            'email' => $player->email, 'password' => 'StrongExamPassword#1',
        ])->assertOk();
    }

    public function test_successful_player_login_not_blocked_after_multiple_successes(): void
    {
        $player = User::factory()->create(['is_admin' => false, 'password' => 'StrongExamPassword#1']);
        for ($i = 0; $i < 8; $i++) {
            $this->postJson('/api/login', [
                'email' => $player->email, 'password' => 'StrongExamPassword#1',
            ])->assertOk();
        }
    }
}
