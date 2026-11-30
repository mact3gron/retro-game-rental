<?php

namespace Tests\Feature;

use App\Models\User;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\DB;
use Tests\TestCase;

/** Never execute these tests against the live MySQL database. */
class RetroWebLoginRateLimitTest extends TestCase
{
    use RefreshDatabase;

    protected function setUp(): void
    {
        $driver = $_SERVER['DB_CONNECTION'] ?? $_ENV['DB_CONNECTION'] ?? getenv('DB_CONNECTION');
        if ($driver !== 'sqlite' || is_file(dirname(__DIR__, 2).'/bootstrap/cache/config.php')) {
            throw new \RuntimeException('BIZTONSAGI STOP: ezt a tesztet csak izolalt SQLite-on futtasd.');
        }
        parent::setUp();
        if (DB::getDefaultConnection() !== 'sqlite') {
            throw new \RuntimeException('BIZTONSAGI STOP: nem SQLite adatbazis.');
        }
        DB::table('site_settings')->where('key', 'public_enabled')->update(['value' => '1']);
    }

    public function test_eight_correct_web_player_logins_do_not_trigger_429(): void
    {
        $user = User::factory()->create(['is_admin' => false, 'password' => 'StrongExamPassword#1']);
        for ($i = 0; $i < 8; $i++) {
            $this->post('/bejelentkezes', ['email' => $user->email, 'password' => 'StrongExamPassword#1'])
                ->assertRedirect(route('home'));
            $this->assertAuthenticatedAs($user);
            $this->post('/kijelentkezes')->assertRedirect(route('home'));
            $this->assertGuest();
        }
    }

    public function test_bad_web_player_logins_display_error_but_good_password_works(): void
    {
        $user = User::factory()->create(['is_admin' => false, 'password' => 'StrongExamPassword#1']);
        for ($i = 0; $i < 7; $i++) {
            $this->from('/bejelentkezes')->post('/bejelentkezes', [
                'email' => $user->email, 'password' => 'WRONG',
            ])->assertRedirect('/bejelentkezes')->assertSessionHasErrors('email');
        }
        $this->post('/bejelentkezes', ['email' => $user->email, 'password' => 'StrongExamPassword#1'])
            ->assertRedirect(route('home'));
    }

    public function test_eight_correct_web_admin_logins_do_not_trigger_429(): void
    {
        $admin = User::factory()->create(['is_admin' => true, 'password' => 'StrongExamPassword#1']);
        for ($i = 0; $i < 8; $i++) {
            $this->post('/admin/bejelentkezes', ['email' => $admin->email, 'password' => 'StrongExamPassword#1'])
                ->assertRedirect(route('retro.admin.dashboard'));
            $this->post('/admin/kijelentkezes')->assertRedirect(route('retro.admin.login'));
            $this->assertGuest();
        }
    }
}
