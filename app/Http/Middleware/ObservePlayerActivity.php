<?php

namespace App\Http\Middleware;

use Carbon\Carbon;
use Closure;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\Auth;
use Illuminate\Support\Facades\DB;
use Symfony\Component\HttpFoundation\Response;

class ObservePlayerActivity
{
    public function handle(Request $request, Closure $next): Response
    {
        $user = Auth::user();
        if ($user && !$user->is_admin) {
            if ($user->is_suspended || $user->is_deleted) {
                Auth::logout();
                $request->session()->invalidate();
                $request->session()->regenerateToken();
                return redirect()->route('login')->withErrors([
                    'email' => 'Ez a fiók jelenleg le van tiltva.',
                ]);
            }

            // Ez közelítő utolsó aktivitás, nem másodpercenkénti megfigyelés.
            // Ritkított mentés: maximum ötpercenként egy adatbázis-írás.
            if (!$user->last_seen_at || Carbon::parse($user->last_seen_at)->lte(now()->subMinutes(5))) {
                DB::table('users')->where('id', $user->id)
                    ->update(['last_seen_at' => now()]);
            }
        }

        return $next($request);
    }
}
