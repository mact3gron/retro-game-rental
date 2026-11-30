<?php

namespace App\Http\Controllers;

use App\Models\User;
use App\Support\RetroLoginLimiter;
use Illuminate\Http\RedirectResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\Auth;
use Illuminate\Support\Facades\Hash;
use Illuminate\Support\Facades\Http;
use Illuminate\Support\Facades\Log;
use Illuminate\Validation\Rules\Password;
use Illuminate\View\View;

class RetroAuthController extends Controller
{
    public function registerForm(): View|RedirectResponse
    {
        return Auth::check() ? redirect()->route('home') : view('auth.register');
    }

    public function register(Request $request): RedirectResponse
    {
        $data = $request->validate([
            'name' => ['required', 'string', 'min:2', 'max:120'],
            'email' => ['required', 'email', 'max:255', 'unique:users,email'],
            'password' => ['required', 'confirmed', Password::min(10)],
            'cf-turnstile-response' => ['required', 'string', 'max:2048'],
        ], [
            'cf-turnstile-response.required' => 'Végezd el a robotellenőrzést a regisztráció előtt.',
        ]);

        // Nem elegendő a böngészőoldali ellenőrzés: a Cloudflare válaszát
        // a Laravel szerveren is ellenőrizzük, mielőtt létrejön a fiók.
        if (! $this->verifyTurnstile($request, $data['cf-turnstile-response'])) {
            return back()->withErrors([
                'turnstile' => app()->environment('local', 'testing')
                    ? 'A robotellenőrzés szerveroldalon nem sikerült. A hiba oka a storage/logs/laravel.log fájlban kereshető a „Retro Turnstile” szövegnél. Próbáld: php artisan retro:turnstile-check'
                    : 'A robotellenőrzés nem sikerült vagy lejárt. Frissítsd az oldalt és próbáld újra.',
            ])->onlyInput('name', 'email');
        }

        $user = User::create([
            'name' => $data['name'],
            'email' => $data['email'],
            'password' => Hash::make($data['password']),
        ]);
        Auth::login($user);
        $request->session()->regenerate();
        $user->forceFill([
            'last_login_at' => now(),
            'last_login_ip' => $request->ip(),
        ])->save();

        return redirect()->route('home')->with('message', 'Sikeres regisztráció. Üdv a Retro Játék Kölcsönzőben!');
    }

    /** Ellenőrizzük a token érvényességét Cloudflare-rel; hiba esetén nincs regisztráció. */
    private function verifyTurnstile(Request $request, string $token): bool
    {
        $siteKey = trim((string) config('retro_turnstile.site_key', ''));
        $secret = trim((string) config('retro_turnstile.secret_key', ''));
        $allowedHosts = config('retro_turnstile.allowed_hostnames', []);
        $local = app()->environment('local', 'testing');

        if ($siteKey === '' || $secret === '' || ! is_array($allowedHosts) || $allowedHosts === []) {
            Log::warning('Retro Turnstile: hiányzó konfiguráció', ['ok' => false, 'reason' => 'config_missing']);
            return false;
        }

        $testSiteKeys = [
            '1x00000000000000000000AA',
            '2x00000000000000000000AB',
            '1x00000000000000000000BB',
            '2x00000000000000000000BB',
            '3x00000000000000000000FF',
        ];
        $testSecrets = [
            '1x0000000000000000000000000000000AA',
            '2x0000000000000000000000000000000AA',
            '3x0000000000000000000000000000000AA',
        ];
        $usingTestSite = in_array($siteKey, $testSiteKeys, true);
        $usingTestSecret = in_array($secret, $testSecrets, true);

        // Soha ne keverjük az éles és a tesztkulcsokat!
        if ($usingTestSite !== $usingTestSecret) {
            Log::warning('Retro Turnstile: eltérő kulcstípus', ['reason' => 'mixed_test_live_keys']);
            return false;
        }
        if (! $local && ($usingTestSite || $usingTestSecret)) {
            Log::warning('Retro Turnstile: éles környezetben tesztkulcs', ['reason' => 'test_key_in_production']);
            return false;
        }

        try {
            $response = Http::asForm()
                ->connectTimeout(5)
                ->timeout(12)
                ->post('https://challenges.cloudflare.com/turnstile/v0/siteverify', [
                    'secret' => $secret,
                    'response' => $token,
                    'remoteip' => $request->ip(),
                ]);
        } catch (\Throwable $e) {
            // Csak helyben írjuk ki a részletes hibát (pl. SSL certificate problem).
            Log::warning('Retro Turnstile: hálózati vagy HTTPS hiba', [
                'reason' => 'network_or_tls',
                'exception' => get_class($e),
                'details' => $local ? $e->getMessage() : null,
            ]);
            return false;
        }

        if (! $response->successful()) {
            Log::warning('Retro Turnstile: Cloudflare HTTP hiba', [
                'reason' => 'http_error', 'status' => $response->status(),
            ]);
            return false;
        }
        $result = $response->json();
        if (! is_array($result) || ($result['success'] ?? false) !== true) {
            Log::warning('Retro Turnstile: érvénytelen vagy lejárt token', [
                'reason' => 'siteverify_rejected',
                // Soha ne naplózzunk titkos kulcsot vagy teljes tokent!
                'codes' => is_array($result) ? ($result['error-codes'] ?? []) : [],
            ]);
            return false;
        }

        $hostname = $result['hostname'] ?? null;

        // A Cloudflare hivatalos dummy Siteverify válasza helyben olykor
        // "example.com" hostnevet ad a localhost/127.0.0.1 helyett.
        // Ezt KIZÁRÓLAG helyi tesztkörnyezetben, és KIZÁRÓLAG a
        // hivatalos teszt site/secret kulcspárral fogadjuk el.
        // Éles kulcsoknál továbbra is szigorú hostname-ellenőrzés marad.
        $localDummyHostname = $local
            && $usingTestSite
            && $usingTestSecret
            && $hostname === 'example.com';

        if (! is_string($hostname)
            || (! in_array($hostname, $allowedHosts, true) && ! $localDummyHostname)) {
            Log::warning('Retro Turnstile: nem engedélyezett hostnév', [
                'reason' => 'hostname_mismatch',
                'hostname' => is_string($hostname) ? $hostname : '(hiányzik)',
                'configured_hosts' => $allowedHosts,
            ]);
            return false;
        }
        if (! $usingTestSite && ($result['action'] ?? null) !== 'register') {
            Log::warning('Retro Turnstile: hibás action', ['reason' => 'wrong_action']);
            return false;
        }
        return true;
    }

    public function loginForm(): View|RedirectResponse
    {
        return Auth::check() ? redirect()->route('home') : view('auth.login');
    }

    public function login(Request $request): RedirectResponse
    {
        $data = $request->validate([
            'email' => ['required', 'email'],
            'password' => ['required', 'string'],
        ]);

        if (! Auth::attempt([
            'email' => $data['email'],
            'password' => $data['password'],
            'is_suspended' => false,
            'is_deleted' => false,
        ])) {
            // A szemelyre / IP-cimre vonatkozo korlat csak hibas belepeseknel no.
            // A webes felulet hibaoldal helyett ertheto visszajelzest ad.
            $limited = RetroLoginLimiter::locked($request, 'web-player', $data['email']);
            if ($limited !== null) {
                $message = (string) ($limited->getData(true)['message'] ?? 'Tul sok hibas belepes. Probald kesobb.');
                return back()->withErrors(['email' => $message])->onlyInput('email');
            }
            RetroLoginLimiter::failed($request, 'web-player', $data['email']);
            return back()->withErrors(['email' => 'Hibás e-mail-cím vagy jelszó.'])->onlyInput('email');
        }

        // Helyes jelszo esetben nem marad az elozo hibas probak miatt tiltas.
        RetroLoginLimiter::succeeded($request, 'web-player', $data['email']);
        $request->session()->regenerate();
        Auth::user()->forceFill([
            'last_login_at' => now(),
            'last_login_ip' => $request->ip(),
        ])->save();

        if (Auth::user()->is_admin) {
            return redirect()->route('retro.admin.dashboard');
        }
        return redirect()->intended(route('home'))->with('message', 'Sikeres bejelentkezés.');
    }

    public function logout(Request $request): RedirectResponse
    {
        Auth::logout();
        $request->session()->invalidate();
        $request->session()->regenerateToken();
        return redirect()->route('home');
    }
}
