<?php

namespace App\Http\Middleware;

use Closure;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\Auth;
use Illuminate\Support\Facades\DB;
use Symfony\Component\HttpFoundation\Response;

class EnsureSiteIsPublic
{
    public function handle(Request $request, Closure $next): Response
    {
        // A bejelentkezett admin a lezárt oldalt is ellenőrizheti.
        if (Auth::check() && (bool) Auth::user()->is_admin) {
            return $next($request);
        }

        $enabled = DB::table('site_settings')
            ->where('key', 'public_enabled')->value('value');

        if ((string) $enabled !== '1') {
            return response()->view('site.offline', [], 503)
                ->header('Cache-Control', 'no-store, private')
                ->header('X-Robots-Tag', 'noindex, nofollow');
        }

        return $next($request);
    }
}
