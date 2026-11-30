<?php

namespace App\Http\Controllers;

use App\Models\User;
use Illuminate\Auth\Events\PasswordReset;
use Illuminate\Http\RedirectResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Hash;
use Illuminate\Support\Facades\Password;
use Illuminate\Support\Str;
use Illuminate\Validation\Rules\Password as PasswordRule;
use Illuminate\View\View;

class RetroPasswordResetController extends Controller
{
    public function requestForm(): View
    {
        return view('auth.forgot-password');
    }

    public function sendLink(Request $request): RedirectResponse
    {
        $request->validate(['email' => ['required', 'email', 'max:255']]);
        $email = strtolower(trim((string) $request->input('email')));
        // Nem fedjük fel, létezik-e a megadott cím, és adminfiókot sem állítunk itt vissza.
        if (User::query()->where('email', $email)->where('is_admin', false)
            ->where('is_deleted', false)->where('is_suspended', false)->exists()) {
            Password::sendResetLink(['email' => $email]);
        }
        return back()->with('message',
            'Ha a megadott e-mail-címhez aktív játékosfiók tartozik, elküldtük a visszaállító hivatkozást.');
    }

    public function resetForm(Request $request, string $token): View
    {
        return view('auth.reset-password', [
            'token' => $token,
            'email' => (string) $request->query('email', ''),
        ]);
    }

    public function reset(Request $request): RedirectResponse
    {
        $data = $request->validate([
            'token' => ['required', 'string'],
            'email' => ['required', 'email', 'max:255'],
            'password' => ['required', 'confirmed', PasswordRule::min(10)],
        ]);
        $user = User::query()->where('email', $data['email'])
            ->where('is_admin', false)->where('is_deleted', false)
            ->where('is_suspended', false)->first();
        if (! $user) {
            return back()->withErrors(['email' => 'A visszaállítási hivatkozás érvénytelen vagy lejárt.']);
        }
        $status = Password::reset($data, function (User $user, string $password): void {
            $user->forceFill([
                'password' => Hash::make($password),
                'remember_token' => Str::random(60),
            ])->save();
            $user->tokens()->delete();
            if (DB::getSchemaBuilder()->hasTable('sessions')) {
                DB::table('sessions')->where('user_id', $user->id)->delete();
            }
            event(new PasswordReset($user));
        });
        if ($status !== Password::PASSWORD_RESET) {
            return back()->withErrors(['email' => 'A visszaállítási hivatkozás érvénytelen vagy lejárt.']);
        }
        return redirect()->route('login')->with('message',
            'Sikeres jelszó-visszaállítás. Most jelentkezz be az új jelszóval.');
    }
}
