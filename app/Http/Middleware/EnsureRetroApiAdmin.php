<?php

namespace App\Http\Middleware;

use Closure;
use Illuminate\Http\Request;
use Symfony\Component\HttpFoundation\Response;

class EnsureRetroApiAdmin
{
    public function handle(Request $request, Closure $next): Response
    {
        $user = $request->user();
        if (! $user || ! (bool) $user->is_admin || $user->is_deleted || $user->is_suspended) {
            return response()->json(['message' => 'Nincs adminisztrátori hozzáférés.'], 403);
        }
        return $next($request);
    }
}
