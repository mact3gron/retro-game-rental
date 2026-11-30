<?php

namespace App\Http\Controllers\Api;

use App\Http\Controllers\Controller;
use App\Models\User;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\Hash;
use App\Support\RetroLoginLimiter;

class RetroApiAuthController extends Controller
{
    public function login(Request $request): JsonResponse
    {
        $data = $request->validate([
            'email' => ['required', 'email', 'max:255'],
            'password' => ['required', 'string'],
        ]);

        $user = User::query()->where('email', $data['email'])->first();
        if (! $user || ! Hash::check($data['password'], $user->password)
            || $user->is_admin || $user->is_suspended || $user->is_deleted) {
            if ($locked = RetroLoginLimiter::locked($request, 'player', $data['email'])) {
                return $locked;
            }

            RetroLoginLimiter::failed($request, 'player', $data['email']);
            return response()->json(['message' => 'Hibás belépési adatok vagy nem használható fiók.'], 401);
        }

        RetroLoginLimiter::succeeded($request, 'player', $data['email']);

        $user->forceFill([
            'last_login_at' => now(),
            'last_login_ip' => $request->ip(),
        ])->save();

        // A token csak a Java kliens által igényelt műveleteket engedélyezi,
        // és 8 órán belül automatikusan lejár.
        $token = $user->createToken('retro-java-client', [
            'games:read', 'loans:read', 'loans:create',
        ], now()->addHours(8));

        return response()->json([
            'token' => $token->plainTextToken,
            'token_type' => 'Bearer',
            'expires_in_hours' => 8,
            'user' => ['id' => $user->id, 'name' => $user->name, 'email' => $user->email],
        ])->header('Cache-Control', 'no-store');
    }

    public function me(Request $request): JsonResponse
    {
        $user = $request->user();
        return response()->json(['id' => $user->id, 'name' => $user->name, 'email' => $user->email]);
    }

    public function logout(Request $request): JsonResponse
    {
        $request->user()->currentAccessToken()?->delete();
        return response()->json(['message' => 'Sikeres kijelentkezés.']);
    }
}
