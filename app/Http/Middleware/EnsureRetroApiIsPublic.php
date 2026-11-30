<?php

namespace App\Http\Middleware;

use Closure;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;
use Symfony\Component\HttpFoundation\Response;

class EnsureRetroApiIsPublic
{
    public function handle(Request $request, Closure $next): Response
    {
        $enabled = DB::table('site_settings')
            ->where('key', 'public_enabled')->value('value');

        if ((string) $enabled !== '1') {
            return response()->json([
                'message' => 'A Retro Játék Kölcsönző jelenleg nem nyilvános.',
            ], 503)->header('Cache-Control', 'no-store, private');
        }

        return $next($request);
    }
}
