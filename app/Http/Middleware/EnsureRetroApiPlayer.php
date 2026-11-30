<?php

namespace App\Http\Middleware;

use Carbon\Carbon;
use Closure;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;
use Symfony\Component\HttpFoundation\Response;

class EnsureRetroApiPlayer
{
    public function handle(Request $request, Closure $next): Response
    {
        $user = $request->user();
        if (! $user || $user->is_admin || $user->is_deleted || $user->is_suspended) {
            return response()->json(['message' => 'Ehhez a fiókhoz nincs hozzáférés.'], 403);
        }

        // Ritkított aktivitás-mentés, a webes profilhoz hasonlóan.
        if (! $user->last_seen_at || Carbon::parse($user->last_seen_at)->lte(now()->subMinutes(5))) {
            DB::table('users')->where('id', $user->id)
                ->update(['last_seen_at' => now()]);
        }

        return $next($request);
    }
}
