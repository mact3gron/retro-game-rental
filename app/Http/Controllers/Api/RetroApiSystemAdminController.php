<?php

namespace App\Http\Controllers\Api;

use App\Http\Controllers\Controller;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;

/** A nyilvanossagi kapcsolo is a Java Arcade admin-kliensbol kezelheto. */
class RetroApiSystemAdminController extends Controller
{
    public function show(Request $request): JsonResponse
    {
        abort_unless($request->user()->tokenCan('admin:site:read'), 403);
        $enabled = (string) DB::table('site_settings')
            ->where('key', 'public_enabled')->value('value') === '1';
        return response()->json(['public_enabled' => $enabled])
            ->header('Cache-Control', 'no-store, private');
    }

    public function update(Request $request): JsonResponse
    {
        abort_unless($request->user()->tokenCan('admin:site:manage'), 403);
        $data = $request->validate(['public_enabled' => ['required', 'boolean']]);
        $enabled = (bool) $data['public_enabled'];
        DB::table('site_settings')->updateOrInsert(
            ['key' => 'public_enabled'],
            ['value' => $enabled ? '1' : '0', 'updated_at' => now()]
        );
        return response()->json([
            'message' => $enabled ? 'A weboldal nyilvanos.' : 'A nyilvanos weboldal ideiglenesen zarva.',
            'public_enabled' => $enabled,
        ])->header('Cache-Control', 'no-store, private');
    }
}
