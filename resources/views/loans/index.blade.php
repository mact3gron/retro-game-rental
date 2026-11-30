@extends('layouts.app')
@section('title','Kölcsönzéseim – Retro Játék Kölcsönző')
@section('content')
<section class="account-shell loan-page"><div class="account-card account-wide">
    <span class="account-kicker">JÁTÉKOS PROFIL</span><h1>Kölcsönzéseim</h1>
    <p>Bejelentkezve: <strong>{{ auth()->user()->name }}</strong></p>
    <a class="account-back" href="{{ route('games.index') }}#katalogus">← Vissza a játékokhoz</a>
    <div class="account-table-wrap"><table class="account-table">
        <thead><tr><th>Játék</th><th>Kölcsönzés</th><th>Állapot</th></tr></thead>
        <tbody>
        @forelse($loans as $loan)
            <tr><td><strong>{{ $loan->title }}</strong><small>{{ $loan->genre }}</small></td>
                <td>{{ \Carbon\Carbon::parse($loan->borrowed_at)->timezone('Europe/Budapest')->format('Y.m.d. H:i') }}</td>
                <td><span class="account-pill {{ $loan->returned_at ? 'is-returned' : 'is-active' }}">{{ $loan->returned_at ? 'Visszahozva' : 'Kikölcsönözve' }}</span></td>
            </tr>
        @empty
            <tr><td colspan="3">Még nincs kölcsönzésed.</td></tr>
        @endforelse
        </tbody>
    </table></div>
    <div class="account-pages">{{ $loans->links() }}</div>
</div></section>
@endsection
