<?php

namespace App\Http\Controllers;

use Illuminate\Http\RedirectResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\Auth;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Hash;
use Illuminate\Support\Facades\Schema;
use Illuminate\Support\Str;
use Illuminate\Validation\Rule;
use Illuminate\Validation\Rules\Password;
use Illuminate\Validation\ValidationException;
use Illuminate\View\View;

class RetroProfileController extends Controller
{
    public function show(Request $request): View
    {
        $loans = DB::table('loans')
            ->join('games', 'games.id', '=', 'loans.game_id')
            ->where('loans.user_id', $request->user()->id)
            ->select('loans.borrowed_at', 'loans.returned_at', 'games.title')
            ->orderByDesc('loans.borrowed_at')
            ->paginate(10);

        $messages = DB::table('messages')
            ->where('user_id', $request->user()->id)
            ->orderByDesc('created_at')->orderByDesc('id')
            ->paginate(12, ['*'], 'uzenetek');

        return view('profile.show', [
            'player' => $request->user(),
            'loans' => $loans,
            'messages' => $messages,
        ]);
    }

    public function sendMessage(Request $request): RedirectResponse
    {
        $validated = $request->validate([
            'body' => ['required', 'string', 'min:3', 'max:2000'],
        ]);

        DB::table('messages')->insert([
            'user_id' => $request->user()->id,
            'body' => trim($validated['body']),
            'sender_role' => 'user',
            'created_at' => now(),
            'updated_at' => now(),
        ]);

        return redirect()->to(route('profile.show') . '#uzenet')
            ->with('message', 'Az üzeneted megérkezett az adminisztrátorhoz.');
    }

    /** Név és e-mail módosítása csak a jelenlegi jelszó megadásával. */
    public function updateDetails(Request $request): RedirectResponse
    {
        abort_if($request->user()->is_admin, 403);
        $user = $request->user();
        $data = $request->validateWithBag('details', [
            'name' => ['required', 'string', 'min:2', 'max:120'],
            'email' => ['required', 'email', 'max:255', Rule::unique('users', 'email')->ignore($user->id)],
            'details_password' => ['required', 'current_password'],
        ]);
        $emailChanged = strcasecmp($user->email, $data['email']) !== 0;
        $user->name = trim($data['name']);
        $user->email = strtolower(trim($data['email']));
        if ($emailChanged) {
            // A rendszer egyelőre nem küld megerősítő e-mailt.
            $user->email_verified_at = null;
        }
        $user->save();
        $request->session()->regenerate();
        return redirect()->to(route('profile.show') . '#adatok')
            ->with('message', 'A profiladataid sikeresen módosultak.');
    }

    /** Jelszócsere – a korábbi jelszó ismerete szükséges. */
    public function updatePassword(Request $request): RedirectResponse
    {
        abort_if($request->user()->is_admin, 403);
        $data = $request->validateWithBag('passwordChange', [
            'old_password' => ['required', 'current_password'],
            'password' => ['required', 'confirmed', Password::min(10)],
        ]);
        $user = $request->user();
        $user->forceFill(['password' => Hash::make($data['password']), 'remember_token' => null])->save();
        // Korábbi Java-s API-bejelentkezések visszavonása is.
        $user->tokens()->delete();

        // Más, adatbázisban tárolt munkamenetek visszavonása.
        if (Schema::hasTable('sessions')) {
            DB::table('sessions')->where('user_id', $user->id)
                ->where('id', '!=', $request->session()->getId())->delete();
        }
        Auth::logout();
        $request->session()->invalidate();
        $request->session()->regenerateToken();
        return redirect()->route('login')->with('message', 'A jelszavad megváltozott. Jelentkezz be az új jelszóval.');
    }

    /** A saját fiók megszüntetése, az aktív kölcsönzés védelmével. */
    public function destroy(Request $request): RedirectResponse
    {
        abort_if($request->user()->is_admin, 403);
        $request->validateWithBag('deleteAccount', [
            'delete_password' => ['required', 'current_password'],
            'delete_confirm' => ['required', 'in:TORLES'],
        ]);
        $id = $request->user()->id;

        DB::transaction(function () use ($id): void {
            $user = DB::table('users')->where('id', $id)->lockForUpdate()->first();
            if (! $user || $user->is_deleted) {
                throw ValidationException::withMessages(['delete_confirm' => 'Ez a fiók már nem aktív.'])->errorBag('deleteAccount');
            }
            if (DB::table('loans')->where('user_id', $id)->whereNull('returned_at')->exists()) {
                throw ValidationException::withMessages([
                    'delete_confirm' => 'Aktív kölcsönzésed van. Előbb az adminisztrátornak rögzítenie kell a visszahozást.',
                ])->errorBag('deleteAccount');
            }
            if (DB::table('reservations')->where('user_id', $id)->where('status', 'pending')->exists()) {
                throw ValidationException::withMessages([
                    'delete_confirm' => 'Aktív foglalásod van. Előbb mondd le a Foglalásaim oldalon.',
                ])->errorBag('deleteAccount');
            }
            // A személyes üzenetek és a szerveren tárolt munkamenetek törlődnek.
            DB::table('messages')->where('user_id', $id)->delete();
            if (Schema::hasTable('sessions')) {
                DB::table('sessions')->where('user_id', $id)->delete();
            }

            if (DB::table('loans')->where('user_id', $id)->exists()
                || DB::table('reservations')->where('user_id', $id)->exists()) {
                // A korábbi kölcsönzések hivatkozásai megmaradnak, a felhasználó adatai nem.
                DB::table('users')->where('id', $id)->update([
                    'name' => 'Törölt felhasználó',
                    'email' => 'torolt-' . $id . '-' . Str::lower(Str::random(10)) . '@deleted.invalid',
                    'password' => Hash::make(Str::random(64)),
                    'remember_token' => null,
                    'email_verified_at' => null,
                    'last_login_at' => null,
                    'last_login_ip' => null,
                    'last_seen_at' => null,
                    'is_suspended' => true,
                    'is_deleted' => true,
                    'deleted_at' => now(),
                    'updated_at' => now(),
                ]);
            } else {
                DB::table('users')->where('id', $id)->delete();
            }
        }, 3);

        Auth::logout();
        $request->session()->invalidate();
        $request->session()->regenerateToken();
        return redirect()->route('home')->with('message', 'A felhasználói fiókod megszűnt.');
    }

}
