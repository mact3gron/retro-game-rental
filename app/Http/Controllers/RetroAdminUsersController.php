<?php

namespace App\Http\Controllers;

use App\Models\User;
use Illuminate\Http\RedirectResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Schema;
use Illuminate\View\View;

class RetroAdminUsersController extends Controller
{
    public function index(Request $request): View
    {
        $validated = $request->validate(['q' => ['nullable', 'string', 'max:120']]);
        $query = trim((string) ($validated['q'] ?? ''));

        $users = User::query()->where('is_admin', false)->where('is_deleted', false)
            ->when($query !== '', fn ($builder) => $builder->where(function ($q) use ($query) {
                $q->where('name', 'like', '%' . $query . '%')
                    ->orWhere('email', 'like', '%' . $query . '%');
            }))
            ->orderByDesc('created_at')->orderByDesc('id')->paginate(20)->withQueryString();

        $ids = $users->pluck('id')->all();
        $activeLoanCounts = $ids ? DB::table('loans')->select('user_id')
            ->selectRaw('COUNT(*) as total')->whereNull('returned_at')
            ->whereIn('user_id', $ids)->groupBy('user_id')->pluck('total', 'user_id') : collect();

        return view('admin.users.index', [
            'users' => $users,
            'activeLoanCounts' => $activeLoanCounts,
            'query' => $query,
        ]);
    }

    public function show(User $user): View
    {
        abort_if($user->is_admin, 403);
        abort_if($user->is_deleted, 404);

        $loans = DB::table('loans')->join('games', 'games.id', '=', 'loans.game_id')
            ->where('loans.user_id', $user->id)
            ->select('loans.borrowed_at', 'loans.returned_at', 'games.title')
            ->orderByDesc('loans.borrowed_at')->limit(15)->get();
        $totalLoans = DB::table('loans')->where('user_id', $user->id)->count();
        $activeLoans = DB::table('loans')->where('user_id', $user->id)->whereNull('returned_at')->count();
        $messages = DB::table('messages')->where('user_id', $user->id)
            ->orderByDesc('created_at')->orderByDesc('id')
            ->paginate(20, ['*'], 'uzenetek');

        return view('admin.users.show', compact('user', 'loans', 'totalLoans', 'activeLoans', 'messages'));
    }

    public function toggleSuspension(User $user): RedirectResponse
    {
        abort_if($user->is_admin, 403);
        abort_if($user->is_deleted, 404);
        $newValue = !$user->is_suspended;
        $user->forceFill(['is_suspended' => $newValue])->save();
        return back()->with('message', $newValue
            ? 'A játékos fiókja letiltva. A következő kéréskor kijelentkeztetjük.'
            : 'A játékos fiókja ismét használható.');
    }

    public function destroy(Request $request, User $user): RedirectResponse
    {
        abort_if($user->is_admin, 403);
        abort_if($user->is_deleted, 404);
        $request->validate(['confirm' => ['required', 'in:TORLES']]);

        // A kölcsönzési előzményeket nem töröljük el, ezért ilyen fióknál csak tiltás lehetséges.
        if (DB::table('loans')->where('user_id', $user->id)->exists()
            || DB::table('reservations')->where('user_id', $user->id)->exists()) {
            return back()->withErrors(['confirm' => 'A fióknak foglalási vagy kölcsönzési előzménye van. Az adatok megőrzése érdekében a letiltást használd.']);
        }

        DB::transaction(function () use ($user): void {
            DB::table('messages')->where('user_id', $user->id)->delete();
            // Ha adatbázisban tárolt munkameneteket használunk, azokat is töröljük.
            if (Schema::hasTable('sessions')) {
                DB::table('sessions')->where('user_id', $user->id)->delete();
            }
            $user->delete();
        });

        return redirect()->route('retro.admin.users.index')
            ->with('message', 'A felhasználó és a hozzá tartozó üzenetek törölve.');
    }
}
