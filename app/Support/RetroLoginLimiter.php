<?php

namespace App\Support;

use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\RateLimiter;

/**
 * Only FAILED API logins consume the limits, rather than every login request.
 * Counters are scoped by purpose and IP; guessed email addresses are hashed.
 * Laravel cache handles the expiry automatically, no migration is required.
 */
final class RetroLoginLimiter
{
    private const WINDOW_SECONDS = 60;
    private const ACCOUNT_MAX_FAILURES = 6;
    private const IP_MAX_FAILURES = 30;

    private static function keys(Request $request, string $purpose, string $email): array
    {
        $ip = (string) $request->ip();
        $identifier = strtolower(trim($email));
        return [
            'retro-login:'.$purpose.':account:'.hash('sha256', $ip.'|'.$identifier),
            'retro-login:'.$purpose.':ip:'.hash('sha256', $ip),
        ];
    }

    public static function locked(Request $request, string $purpose, string $email): ?JsonResponse
    {
        [$account, $ip] = self::keys($request, $purpose, $email);
        if (! RateLimiter::tooManyAttempts($account, self::ACCOUNT_MAX_FAILURES)
            && ! RateLimiter::tooManyAttempts($ip, self::IP_MAX_FAILURES)) {
            return null;
        }
        $seconds = max(1, RateLimiter::availableIn($account), RateLimiter::availableIn($ip));
        return response()->json([
            'message' => 'Túl sok sikertelen bejelentkezési kísérlet. Próbáld újra '.$seconds.' másodperc múlva.',
            'retry_after' => $seconds,
        ], 429)->header('Retry-After', (string) $seconds)->header('Cache-Control', 'no-store');
    }

    public static function failed(Request $request, string $purpose, string $email): void
    {
        [$account, $ip] = self::keys($request, $purpose, $email);
        RateLimiter::hit($account, self::WINDOW_SECONDS);
        RateLimiter::hit($ip, self::WINDOW_SECONDS);
    }

    public static function succeeded(Request $request, string $purpose, string $email): void
    {
        // Do not erase the IP-wide failed-login counter: otherwise an attacker
        // could reset it by logging in successfully to one account.
        [$account] = self::keys($request, $purpose, $email);
        RateLimiter::clear($account);
    }
}
