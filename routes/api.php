<?php

use App\Http\Controllers\Api\RetroApiAuthController;
use App\Http\Controllers\Api\RetroApiGamesController;
use App\Http\Controllers\Api\RetroApiLoansController;
use App\Http\Controllers\Api\RetroApiReservationsController;
use App\Http\Controllers\Api\RetroApiInventoryAdminController;
use App\Http\Controllers\Api\RetroApiAdminPeopleController;
use App\Http\Controllers\Api\RetroApiSystemAdminController;
use App\Http\Controllers\Api\RetroApiAdminController;
use App\Http\Middleware\EnsureRetroApiIsPublic;
use App\Http\Middleware\EnsureRetroApiPlayer;
use App\Http\Middleware\EnsureRetroApiAdmin;
use Illuminate\Support\Facades\Route;

// A Laravel az api.php útvonalakat /api előtaggal teszi elérhetővé.
// Ne maradjon vak a Java kliens akkor sem, ha az oldalt az admin lekapcsolta.
Route::get('/ping', function (): \Illuminate\Http\JsonResponse {
    $enabled = (string) \Illuminate\Support\Facades\DB::table('site_settings')
        ->where('key', 'public_enabled')->value('value') === '1';
    $games = \Illuminate\Support\Facades\DB::table('games')->count();
    return response()->json([
        'service' => 'retro-game-api', 'api_version' => 31,
        'public_enabled' => $enabled, 'games_count' => $games,
    ])->header('Cache-Control', 'no-store, private');
})->middleware('throttle:30,1');

Route::middleware(EnsureRetroApiIsPublic::class)->group(function (): void {
    Route::get('/games', [RetroApiGamesController::class, 'index'])->middleware('throttle:60,1');
    Route::get('/games/{game}', [RetroApiGamesController::class, 'show'])
        ->whereNumber('game')->middleware('throttle:60,1');

    Route::post('/login', [RetroApiAuthController::class, 'login']); // Hibás próbák limitje a controllerben
    Route::middleware(['auth:sanctum', EnsureRetroApiPlayer::class])->group(function (): void {
        Route::get('/me', [RetroApiAuthController::class, 'me']);
        Route::post('/logout', [RetroApiAuthController::class, 'logout']);
        Route::get('/my-loans', [RetroApiLoansController::class, 'index']);
        Route::get('/my-reservations', [RetroApiReservationsController::class, 'index']);
        Route::post('/games/{game}/reserve', [RetroApiReservationsController::class, 'store'])
            ->whereNumber('game')->middleware('throttle:10,1');
        Route::post('/my-reservations/{reservation}/cancel', [RetroApiReservationsController::class, 'cancel'])
            ->whereNumber('reservation')->middleware('throttle:10,1');
        // Régi Java kliensek kompatibilitása: a /borrow ezután foglalást hoz létre, nem kölcsönzést.
        Route::post('/games/{game}/borrow', [RetroApiReservationsController::class, 'store'])
            ->whereNumber('game')->middleware('throttle:10,1');
    });
});

// Az admin-API a webes RETRO CONTROL-hoz hasonlóan rejtett weboldal mellett is elérhető.
// A jelszó, az admin szerepkör, a Sanctum-token és a tokenjogosultság is ellenőrzött.
Route::post('/admin/login', [RetroApiAdminController::class, 'login']); // Csak a sikertelen próbák számítanak
Route::middleware(['auth:sanctum', EnsureRetroApiAdmin::class])->prefix('admin')->group(function (): void {
    // Az admin-katalogus nem fugg a weboldal nyilvanossagi kapcsolojatol.
    Route::get('/games', [RetroApiGamesController::class, 'index']);
    Route::get('/games/{game}', [RetroApiGamesController::class, 'show'])->whereNumber('game');
    Route::get('/site', [RetroApiSystemAdminController::class, 'show']);
    Route::patch('/site', [RetroApiSystemAdminController::class, 'update'])->middleware('throttle:10,1');
    Route::post('/logout', [RetroApiAdminController::class, 'logout']);
    Route::post('/games', [RetroApiAdminController::class, 'storeGame'])
        ->middleware('throttle:20,1');
    Route::get('/users', [RetroApiAdminController::class, 'users'])
        ->middleware('throttle:30,1');
    Route::get('/loans', [RetroApiAdminController::class, 'loans'])
        ->middleware('throttle:30,1');
    Route::get('/reservations', [RetroApiInventoryAdminController::class, 'reservations']);
    Route::post('/reservations/{reservation}/collect', [RetroApiInventoryAdminController::class, 'collect'])->whereNumber('reservation');
    Route::post('/reservations/{reservation}/cancel', [RetroApiInventoryAdminController::class, 'cancelReservation'])->whereNumber('reservation');
    Route::post('/loans/{loan}/return', [RetroApiInventoryAdminController::class, 'returnLoan'])->whereNumber('loan');
    Route::put('/games/{game}', [RetroApiInventoryAdminController::class, 'updateGame'])->whereNumber('game');
    Route::patch('/games/{game}/active', [RetroApiInventoryAdminController::class, 'setActive'])->whereNumber('game');
    // Külön végpont a valódi Delete-hez, az előzmények védelmével.
    Route::delete('/games/{game}/permanent', [RetroApiInventoryAdminController::class, 'permanentlyDeleteGame'])
        ->whereNumber('game')->middleware('throttle:10,1');
    Route::delete('/games/{game}', [RetroApiInventoryAdminController::class, 'removeGame'])->whereNumber('game');
    Route::get('/messages', [RetroApiAdminPeopleController::class, 'messages']);
    Route::patch('/messages/{message}/read', [RetroApiAdminPeopleController::class, 'markRead'])
        ->whereNumber('message')->middleware('throttle:60,1');
    Route::patch('/messages/{message}/archive', [RetroApiAdminPeopleController::class, 'archive'])
        ->whereNumber('message')->middleware('throttle:30,1');
    Route::post('/users/{user}/messages', [RetroApiAdminPeopleController::class, 'send'])->whereNumber('user')->middleware('throttle:20,1');
    Route::patch('/users/{user}/suspension', [RetroApiAdminPeopleController::class, 'suspension'])->whereNumber('user');
    Route::delete('/users/{user}', [RetroApiAdminPeopleController::class, 'destroy'])->whereNumber('user');
});
