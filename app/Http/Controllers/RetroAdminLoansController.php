<?php

namespace App\Http\Controllers;

use App\Services\RetroInventory;
use Illuminate\Http\RedirectResponse;
use Illuminate\Support\Facades\DB;
use Illuminate\View\View;

class RetroAdminLoansController extends Controller
{
    public function index(): View
    {
        $loans = DB::table('loans')
            ->join('games', 'games.id', '=', 'loans.game_id')
            ->join('users', 'users.id', '=', 'loans.user_id')
            ->select('loans.*', 'games.title', 'users.name', 'users.email')
            ->orderByRaw('returned_at IS NOT NULL ASC')
            ->orderByDesc('borrowed_at')->paginate(25);

        return view('admin.loans.index', ['loans' => $loans]);
    }

    public function close(int $loan): RedirectResponse
    {
        $closed = RetroInventory::returnLoan($loan);
        return back()->with('message', $closed
            ? 'A kölcsönzés lezárva. Az állapot az aktív/inaktív jelzésnek megfelelően frissült.'
            : 'A kölcsönzés már lezárt vagy nem található.');
    }
}
