<?php

namespace App\Http\Controllers;

use App\Models\Game;
use App\Support\RetroLoginLimiter;
use Illuminate\Http\RedirectResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\Auth;
use Illuminate\Support\Facades\DB;
use Illuminate\View\View;

class RetroAdminController extends Controller
{
    public function loginForm(): View|RedirectResponse
    {
        if (Auth::check() && (bool) Auth::user()->is_admin) {
            return redirect()->route('retro.admin.dashboard');
        }
        return view('admin.login');
    }

    public function login(Request $request): RedirectResponse
    {
        $credentials = $request->validate([
            'email' => ['required', 'email', 'max:255'],
            'password' => ['required', 'string'],
        ]);

        // A felhasználó megléte nem következtethető ki a hibaüzenetből.
        if (!Auth::attempt([
            'email' => $credentials['email'],
            'password' => $credentials['password'],
            'is_admin' => true,
        ])) {
            $limited = RetroLoginLimiter::locked($request, 'web-admin', $credentials['email']);
            if ($limited !== null) {
                $message = (string) ($limited->getData(true)['message'] ?? 'Tul sok hibas belepes. Probald kesobb.');
                return back()->withErrors(['email' => $message])->onlyInput('email');
            }
            RetroLoginLimiter::failed($request, 'web-admin', $credentials['email']);
            return back()->withErrors([
                'email' => 'Hibás bejelentkezési adatok.',
            ])->onlyInput('email');
        }

        RetroLoginLimiter::succeeded($request, 'web-admin', $credentials['email']);
        $request->session()->regenerate();
        Auth::user()->forceFill([
            'last_login_at' => now(),
            'last_login_ip' => $request->ip(),
        ])->save();

        return redirect()->route('retro.admin.dashboard');
    }

    public function dashboard(): View
    {
        $publicEnabled = (string) DB::table('site_settings')
            ->where('key', 'public_enabled')->value('value') === '1';

        return view('admin.dashboard', [
            'publicEnabled' => $publicEnabled,
            'totalGames' => Game::count(),
            'admin' => Auth::user(),
        ]);
    }

    public function setVisibility(Request $request): RedirectResponse
    {
        $validated = $request->validate([
            'public_enabled' => ['required', 'in:0,1'],
        ]);

        DB::table('site_settings')->updateOrInsert(
            ['key' => 'public_enabled'],
            ['value' => $validated['public_enabled'], 'updated_at' => now()]
        );

        return back()->with('message', $validated['public_enabled'] === '1'
            ? 'A weboldal mostantól nyilvános.'
            : 'A weboldal nyilvános elérése kikapcsolva.');
    }

    public function logout(Request $request): RedirectResponse
    {
        Auth::logout();
        $request->session()->invalidate();
        $request->session()->regenerateToken();
        return redirect()->route('retro.admin.login');
    }
}
