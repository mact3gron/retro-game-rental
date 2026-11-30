<?php

use App\Http\Controllers\GameController;
use App\Http\Controllers\RetroAdminController;
use App\Http\Controllers\RetroAdminGamesController;
use App\Http\Controllers\RetroAdminLoansController;
use App\Http\Controllers\RetroAuthController;
use App\Http\Controllers\RetroLoanController;
use App\Http\Controllers\RetroReservationController;
use App\Http\Controllers\RetroAdminReservationsController;
use App\Http\Controllers\RetroPasswordResetController;
use App\Services\RetroInventory;
use App\Http\Controllers\RetroProfileController;
use App\Http\Controllers\RetroAdminMessagesController;
use App\Http\Controllers\RetroAdminUsersController;
use App\Http\Middleware\ObservePlayerActivity;
use App\Http\Middleware\EnsureRetroAdmin;
use App\Http\Middleware\EnsureSiteIsPublic;
use Illuminate\Support\Facades\Route;

// Az admin belépését és a kezelőfelületet a publikus kapcsoló nem zárja el.
Route::get('/admin/bejelentkezes', [RetroAdminController::class, 'loginForm'])->name('retro.admin.login');
// A webes bejelentkezes csak a sikertelen probalkozasokat szamlalja a controllerben.
Route::post('/admin/bejelentkezes', [RetroAdminController::class, 'login'])->name('retro.admin.login.submit');
Route::middleware(EnsureRetroAdmin::class)->group(function (): void {
    Route::get('/admin', [RetroAdminController::class, 'dashboard'])->name('retro.admin.dashboard');
    Route::post('/admin/nyilvanossag', [RetroAdminController::class, 'setVisibility'])->name('retro.admin.visibility');
    Route::post('/admin/kijelentkezes', [RetroAdminController::class, 'logout'])->name('retro.admin.logout');
    Route::get('/admin/jatekok', [RetroAdminGamesController::class, 'index'])->name('retro.admin.games.index');
    Route::get('/admin/jatekok/uj', [RetroAdminGamesController::class, 'create'])->name('retro.admin.games.create');
    Route::post('/admin/jatekok', [RetroAdminGamesController::class, 'store'])->name('retro.admin.games.store');
    Route::get('/admin/jatekok/{game}/szerkesztes', [RetroAdminGamesController::class, 'edit'])->name('retro.admin.games.edit');
    Route::put('/admin/jatekok/{game}', [RetroAdminGamesController::class, 'update'])->name('retro.admin.games.update');
    Route::delete('/admin/jatekok/{game}', [RetroAdminGamesController::class, 'destroy'])->name('retro.admin.games.destroy');
    Route::get('/admin/kolcsonzesek', [RetroAdminLoansController::class, 'index'])->name('retro.admin.loans.index');
    Route::get('/admin/foglalasok', [RetroAdminReservationsController::class, 'index'])->name('retro.admin.reservations.index');
    Route::post('/admin/foglalasok/{reservation}/atvetel', [RetroAdminReservationsController::class, 'collect'])
        ->middleware('throttle:20,1')->name('retro.admin.reservations.collect');
    Route::post('/admin/foglalasok/{reservation}/lemondas', [RetroAdminReservationsController::class, 'cancel'])
        ->middleware('throttle:20,1')->name('retro.admin.reservations.cancel');
    Route::patch('/admin/jatekok/{game}/aktivitas', [RetroAdminReservationsController::class, 'active'])
        ->middleware('throttle:20,1')->name('retro.admin.games.active');
    Route::get('/admin/uzenetek', [RetroAdminMessagesController::class, 'index'])->name('retro.admin.messages.index');
    Route::post('/admin/felhasznalok/{user}/uzenet', [RetroAdminMessagesController::class, 'send'])
        ->middleware('throttle:5,1')->name('retro.admin.users.message');
    Route::get('/admin/felhasznalok', [RetroAdminUsersController::class, 'index'])->name('retro.admin.users.index');
    Route::get('/admin/felhasznalok/{user}', [RetroAdminUsersController::class, 'show'])->name('retro.admin.users.show');
    Route::post('/admin/felhasznalok/{user}/tiltas', [RetroAdminUsersController::class, 'toggleSuspension'])->name('retro.admin.users.toggle');
    Route::delete('/admin/felhasznalok/{user}', [RetroAdminUsersController::class, 'destroy'])->name('retro.admin.users.destroy');
    Route::post('/admin/kolcsonzesek/{loan}/lezaras', [RetroAdminLoansController::class, 'close'])->name('retro.admin.loans.close');
});

// Kijelentkezés akkor is működjön, ha időközben lekapcsolják a nyilvános oldalt.
Route::post('/kijelentkezes', [RetroAuthController::class, 'logout'])->middleware('auth')->name('logout');

Route::middleware([EnsureSiteIsPublic::class, ObservePlayerActivity::class])->group(function (): void {
    Route::get('/', [GameController::class, 'index'])->name('home');
    Route::get('/jatekok', [GameController::class, 'index'])->name('games.index');
    // 23. lepes: egyszerre a kepernyon lathato jatekok elerhetosege, lapujratoltes nelkul.
    Route::get('/jatekok/elo-statusz', function (\Illuminate\Http\Request $request) {
        $validated = $request->validate([
            'ids' => ['required', 'string', 'max:1200', 'regex:/^\d+(,\d+)*$/'],
        ]);
        $ids = array_values(array_unique(array_map('intval', explode(',', $validated['ids']))));
        if (count($ids) > 100 || in_array(0, $ids, true)) {
            return response()->json(['message' => 'Tul sok vagy ervenytelen jatekazonosito.'], 422);
        }
        RetroInventory::expireDue();
        $games = array_values(RetroInventory::statuses($ids));
        return response()->json(['games' => $games], 200, [
            'Cache-Control' => 'no-store, private, max-age=0',
        ]);
    })->middleware('throttle:120,1')->name('games.live-status');
    Route::get('/jatekok/{game}', [GameController::class, 'show'])->name('games.show');

    Route::middleware('guest')->group(function (): void {
        Route::get('/regisztracio', [RetroAuthController::class, 'registerForm'])->name('register');
        Route::post('/regisztracio', [RetroAuthController::class, 'register'])->middleware('throttle:5,1')->name('register.submit');
        Route::get('/elfelejtett-jelszo', [RetroPasswordResetController::class, 'requestForm'])->name('password.request');
        Route::post('/elfelejtett-jelszo', [RetroPasswordResetController::class, 'sendLink'])
            ->middleware('throttle:3,1')->name('password.email');
        Route::get('/jelszo-visszaallitas/{token}', [RetroPasswordResetController::class, 'resetForm'])
            ->name('password.reset');
        Route::post('/jelszo-visszaallitas', [RetroPasswordResetController::class, 'reset'])
            ->middleware('throttle:5,1')->name('password.update');
        Route::get('/bejelentkezes', [RetroAuthController::class, 'loginForm'])->name('login');
        // Sikeres belepes ne fogyassza az IP-cim szerinti keretet.
        Route::post('/bejelentkezes', [RetroAuthController::class, 'login'])->name('login.submit');
    });
    Route::middleware('auth')->group(function (): void {
        Route::get('/profil', [RetroProfileController::class, 'show'])->name('profile.show');
        Route::put('/profil/adataim', [RetroProfileController::class, 'updateDetails'])
            ->middleware('throttle:5,1')->name('profile.update.details');
        Route::put('/profil/jelszo', [RetroProfileController::class, 'updatePassword'])
            ->middleware('throttle:5,1')->name('profile.update.password');
        Route::delete('/profil/fiok', [RetroProfileController::class, 'destroy'])
            ->middleware('throttle:3,1')->name('profile.destroy');
        Route::post('/profil/uzenet', [RetroProfileController::class, 'sendMessage'])
            ->middleware('throttle:3,1')->name('profile.message');
        Route::get('/kolcsonzeseim', [RetroLoanController::class, 'index'])->name('loans.index');
        Route::get('/foglalasaim', [RetroReservationController::class, 'index'])->name('reservations.index');
        Route::post('/jatekok/{game}/foglalas', [RetroReservationController::class, 'store'])
            ->middleware('throttle:10,1')->name('reservations.store');
        Route::post('/foglalasaim/{reservation}/lemondas', [RetroReservationController::class, 'cancel'])
            ->middleware('throttle:10,1')->name('reservations.cancel');
        // Korábbi POST URL kompatibilitás: már nem kölcsönöz, csak foglal.
        Route::post('/jatekok/{game}/kolcsonzes', [RetroReservationController::class, 'store'])
            ->middleware('throttle:10,1')->name('loans.store');
    });
});
