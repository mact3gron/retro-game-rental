<?php

namespace App\Http\Controllers\Api;

use App\Http\Controllers\Controller;
use App\Models\Game;
use App\Models\User;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Hash;
use App\Support\RetroLoginLimiter;

class RetroApiAdminController extends Controller
{
    public function login(Request $request): JsonResponse
    {
        $credentials = $request->validate([
            'email' => ['required', 'email', 'max:255'],
            'password' => ['required', 'string'],
        ]);

        $user = User::query()->where('email', $credentials['email'])->first();
        if (! $user || ! Hash::check($credentials['password'], $user->password)
            || ! (bool) $user->is_admin || $user->is_suspended || $user->is_deleted) {
            if ($locked = RetroLoginLimiter::locked($request, 'admin', $credentials['email'])) {
                return $locked;
            }

            RetroLoginLimiter::failed($request, 'admin', $credentials['email']);
            return response()->json(['message' => 'Hibás belépési adatok vagy nincs adminisztrátori jogosultság.'], 401);
        }

        RetroLoginLimiter::succeeded($request, 'admin', $credentials['email']);

        $user->forceFill([
            'last_login_at' => now(),
            'last_login_ip' => $request->ip(),
        ])->save();

        // A token csak a kifejezetten szükséges admin műveletekhez érvényes.
        $token = $user->createToken('retro-java-admin', [
            'admin:games:create', 'admin:games:update', 'admin:games:read', 'admin:games:delete',
            'admin:site:read', 'admin:site:manage',
            'admin:users:read', 'admin:loans:read', 'admin:loans:manage',
            'admin:reservations:read', 'admin:reservations:manage',
            'admin:users:manage', 'admin:messages:read', 'admin:messages:send',
        ], now()->addHours(8));

        return response()->json([
            'token' => $token->plainTextToken,
            'token_type' => 'Bearer',
            'expires_in_hours' => 8,
            'role' => 'admin',
            'user' => [
                'id' => $user->id,
                'name' => $user->name,
                'email' => $user->email,
            ],
        ])->header('Cache-Control', 'no-store');
    }

    public function logout(Request $request): JsonResponse
    {
        $request->user()->currentAccessToken()?->delete();
        return response()->json(['message' => 'Adminisztrátori kijelentkezés sikeres.'])
            ->header('Cache-Control', 'no-store');
    }

    public function storeGame(Request $request): JsonResponse
    {
        if (! $request->user()->tokenCan('admin:games:create')) {
            return response()->json(['message' => 'Nincs jogosultság új játék felvételére.'], 403);
        }

        // Ugyanaz a mezőkészlet és validáció, mint a webes admin játékfelvételnél.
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

        $game = new Game();
        $game->forceFill($data + ['is_available' => true])->save();
        return response()->json([
            'message' => 'A játék sikeresen hozzáadva.',
            'data' => ['id' => $game->id, 'title' => $game->title],
        ], 201)->header('Cache-Control', 'no-store');
    }

    public function users(Request $request): JsonResponse
    {
        if (! $request->user()->tokenCan('admin:users:read')) {
            return response()->json(['message' => 'Nincs jogosultság a felhasználókhoz.'], 403);
        }
        $users = User::query()->where('is_admin', false)->where('is_deleted', false)
            ->orderByDesc('created_at')->limit(100)->get([
                'id', 'name', 'email', 'created_at', 'last_seen_at', 'last_login_at', 'is_suspended',
            ]);
        return response()->json(['data' => $users])->header('Cache-Control', 'no-store, private');
    }

    public function loans(Request $request): JsonResponse
    {
        if (! $request->user()->tokenCan('admin:loans:read')) {
            return response()->json(['message' => 'Nincs jogosultság a kölcsönzésekhez.'], 403);
        }
        $loans = DB::table('loans')
            ->join('games', 'games.id', '=', 'loans.game_id')
            ->leftJoin('users', 'users.id', '=', 'loans.user_id')
            ->orderByRaw('CASE WHEN loans.returned_at IS NULL THEN 0 ELSE 1 END')
            ->orderByDesc('loans.borrowed_at')
            ->limit(100)
            ->get([
                'loans.id', 'games.title as game_title', 'users.name as player_name',
                'loans.borrowed_at', 'loans.returned_at',
            ]);
        return response()->json(['data' => $loans])->header('Cache-Control', 'no-store, private');
    }
}
