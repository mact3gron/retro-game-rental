<?php

namespace App\Http\Controllers;

use App\Models\User;
use Illuminate\Http\RedirectResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;
use Illuminate\View\View;

class RetroAdminMessagesController extends Controller
{
    public function index(): View
    {
        $messages = DB::table('messages')
            ->join('users', 'users.id', '=', 'messages.user_id')
            ->where('users.is_admin', false)
            ->where('users.is_deleted', false)
            ->select('messages.id', 'messages.body', 'messages.sender_role', 'messages.created_at',
                'users.id as user_id', 'users.name', 'users.email')
            ->orderByDesc('messages.created_at')->orderByDesc('messages.id')
            ->paginate(20);

        return view('admin.messages.index', compact('messages'));
    }

    public function send(Request $request, User $user): RedirectResponse
    {
        abort_if($user->is_admin, 403);
        abort_if($user->is_deleted, 404);
        $data = $request->validate([
            'body' => ['required', 'string', 'min:3', 'max:2000'],
        ]);

        DB::table('messages')->insert([
            'user_id' => $user->id,
            'sender_role' => 'admin',
            'body' => trim($data['body']),
            'created_at' => now(),
            'updated_at' => now(),
        ]);

        return redirect()->route('retro.admin.users.show', $user)
            ->with('message', 'Az üzenet elküldve. A játékos a profiljában olvashatja el.');
    }
}
