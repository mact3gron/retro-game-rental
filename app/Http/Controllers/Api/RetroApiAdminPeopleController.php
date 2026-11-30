<?php

namespace App\Http\Controllers\Api;

use App\Http\Controllers\Controller;
use App\Models\User;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Schema;

/** A Java adminfelület játékos- és üzenetkezelő műveletei. */
class RetroApiAdminPeopleController extends Controller
{
    private function permit(Request $request, string $ability): void
    {
        abort_unless($request->user() && $request->user()->tokenCan($ability), 403);
    }

    public function messages(Request $request): JsonResponse
    {
        $this->permit($request, 'admin:messages:read');
        $validated = $request->validate([
            'user_id' => ['nullable', 'integer', 'min:1'],
            'archived' => ['nullable', 'boolean'],
        ]);
        $archived = (bool) ($validated['archived'] ?? false);
        $messages = DB::table('messages')
            ->join('users', 'users.id', '=', 'messages.user_id')
            ->where('users.is_admin', false)
            ->where('users.is_deleted', false)
            ->when($archived,
                fn ($q) => $q->whereNotNull('messages.admin_archived_at'),
                fn ($q) => $q->whereNull('messages.admin_archived_at'))
            ->when(isset($validated['user_id']), fn ($q) => $q->where('messages.user_id', (int) $validated['user_id']))
            ->orderByDesc('messages.created_at')->orderByDesc('messages.id')
            ->limit(100)
            ->get(['messages.id', 'messages.user_id', 'users.name as player_name',
                'messages.body', 'messages.sender_role', 'messages.created_at',
                'messages.admin_read_at', 'messages.admin_archived_at']);
        return response()->json(['data' => $messages])->header('Cache-Control', 'no-store, private');
    }

    /** Az admin postaláda olvasási állapota adatbázisban tárolódik. */
    public function markRead(Request $request, int $message): JsonResponse
    {
        $this->permit($request, 'admin:messages:read');
        $this->assertPlayerMessage($message);
        DB::table('messages')->where('id', $message)->whereNull('admin_read_at')
            ->update(['admin_read_at' => now(), 'updated_at' => now()]);
        return response()->json(['message' => 'Olvasottnak jelölve.'])->header('Cache-Control', 'no-store, private');
    }

    /** Archiválás, visszaállítás: nem törli a játékos beszélgetését. */
    public function archive(Request $request, int $message): JsonResponse
    {
        $this->permit($request, 'admin:messages:read');
        $data = $request->validate(['archived' => ['required', 'boolean']]);
        $this->assertPlayerMessage($message);
        DB::table('messages')->where('id', $message)->update([
            'admin_archived_at' => $data['archived'] ? now() : null,
            'updated_at' => now(),
        ]);
        return response()->json(['message' => $data['archived'] ? 'Archiválva.' : 'Visszaállítva.'])
            ->header('Cache-Control', 'no-store, private');
    }

    private function assertPlayerMessage(int $message): void
    {
        abort_unless(DB::table('messages')
            ->join('users', 'users.id', '=', 'messages.user_id')
            ->where('messages.id', $message)
            ->where('users.is_admin', false)
            ->where('users.is_deleted', false)
            ->exists(), 404);
    }

    public function send(Request $request, User $user): JsonResponse
    {
        $this->permit($request, 'admin:messages:send');
        abort_if($user->is_admin, 403);
        abort_if($user->is_deleted, 404);
        $body = $request->validate(['body' => ['required', 'string', 'min:3', 'max:2000']])['body'];
        $id = DB::table('messages')->insertGetId([
            'user_id' => $user->id, 'sender_role' => 'admin', 'body' => trim($body),
            'created_at' => now(), 'updated_at' => now(),
        ]);
        return response()->json(['message' => 'Üzenet elküldve.', 'id' => $id], 201);
    }

    public function suspension(Request $request, User $user): JsonResponse
    {
        $this->permit($request, 'admin:users:manage');
        abort_if($user->is_admin, 403);
        abort_if($user->is_deleted, 404);
        $data = $request->validate(['is_suspended' => ['required', 'boolean']]);
        $value = (bool) $data['is_suspended'];
        $user->forceFill(['is_suspended' => $value])->save();
        // Nem elég GUI-ból tiltani: a korábbi Java-belépéseket is visszavonjuk.
        if ($value) {
            $user->tokens()->delete();
            if (Schema::hasTable('sessions')) DB::table('sessions')->where('user_id', $user->id)->delete();
        }
        return response()->json(['message' => $value ? 'Játékos letiltva.' : 'Játékos feloldva.', 'is_suspended' => $value]);
    }

    public function destroy(Request $request, User $user): JsonResponse
    {
        $this->permit($request, 'admin:users:manage');
        abort_if($user->is_admin, 403);
        abort_if($user->is_deleted, 404);
        if (DB::table('loans')->where('user_id', $user->id)->exists()
            || DB::table('reservations')->where('user_id', $user->id)->exists()) {
            return response()->json([
                'message' => 'Van foglalási vagy kölcsönzési előzmény. A fiók törlése helyett tiltsd le.',
            ], 409);
        }
        DB::transaction(function () use ($user): void {
            DB::table('messages')->where('user_id', $user->id)->delete();
            $user->tokens()->delete();
            if (Schema::hasTable('sessions')) DB::table('sessions')->where('user_id', $user->id)->delete();
            $user->delete();
        }, 3);
        return response()->json(['message' => 'Játékos törölve (előzmény nem tartozott a fiókhoz).']);
    }
}
