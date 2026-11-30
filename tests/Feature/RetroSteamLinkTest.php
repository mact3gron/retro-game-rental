<?php

namespace Tests\Feature;

use App\Models\User;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\DB;
use Laravel\Sanctum\Sanctum;
use Tests\TestCase;

/** Kizárólag teszt SQLite adatbázisban fusson; nem nyúl az éles játékokhoz. */
class RetroSteamLinkTest extends TestCase
{
    use RefreshDatabase;

    protected function setUp(): void
    {
        $driver = $_SERVER['DB_CONNECTION'] ?? $_ENV['DB_CONNECTION'] ?? getenv('DB_CONNECTION');
        if ($driver !== 'sqlite' || is_file(dirname(__DIR__, 2) . '/bootstrap/cache/config.php')) {
            throw new \RuntimeException('STOP: a Steam link teszthez SQLite és cache nélküli konfiguráció kell.');
        }
        parent::setUp();
        if (DB::getDefaultConnection() !== 'sqlite') {
            throw new \RuntimeException('STOP: nem SQLite adatbázis!');
        }
    }

    private function admin(): void
    {
        Sanctum::actingAs(User::factory()->create(['is_admin' => true]), [
            'admin:games:create', 'admin:games:update', 'admin:games:read',
        ]);
    }

    public function test_steam_link_can_be_created_edited_read_and_cleared(): void
    {
        $this->admin();
        $id = $this->postJson('/api/admin/games', [
            'title' => 'Steam tesztjatek',
            'steam_url' => 'https://store.steampowered.com/app/221380/',
        ])->assertCreated()->json('data.id');

        $this->assertDatabaseHas('games', [
            'id' => $id, 'steam_url' => 'https://store.steampowered.com/app/221380/',
        ]);
        $this->getJson('/api/admin/games/'.$id)
            ->assertOk()->assertJsonPath('data.steam_url', 'https://store.steampowered.com/app/221380/');
        $this->putJson('/api/admin/games/'.$id, [
            'title' => 'Steam tesztjatek',
            'steam_url' => 'https://steamdb.info/app/221380/',
        ])->assertOk();
        $this->assertDatabaseHas('games', ['id' => $id, 'steam_url' => 'https://steamdb.info/app/221380/']);
        $this->putJson('/api/admin/games/'.$id, [
            'title' => 'Steam tesztjatek', 'steam_url' => null,
        ])->assertOk();
        $this->assertDatabaseHas('games', ['id' => $id, 'steam_url' => null]);
    }

    public function test_unsafe_external_urls_are_rejected(): void
    {
        $this->admin();
        foreach ([
            'http://store.steampowered.com/app/10/',
            'https://store.steampowered.com.attacker.invalid/path',
            'https://evil.invalid/redirect',
            'javascript:alert(1)',
        ] as $link) {
            $this->postJson('/api/admin/games', [
                'title' => 'Nem megfelelo URL', 'steam_url' => $link,
            ])->assertUnprocessable()->assertJsonValidationErrors('steam_url');
        }
    }
}
