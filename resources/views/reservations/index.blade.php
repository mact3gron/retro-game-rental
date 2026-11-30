@extends('layouts.app')
@section('title', 'Foglalásaim – Retro Játék Kölcsönző')
@section('content')
<section class="account-shell loan-page"><div class="account-card account-wide">
    <span class="account-kicker">JÁTÉKOS PROFIL</span>
    <h1>Foglalásaim</h1>
    <p>A játékokat 48 órára foglalhatod le. A lemezt személyesen az adminisztrátor adja át.</p>
    @if(session('message'))<p class="retro-reservation-alert">{{ session('message') }}</p>@endif
    @if($errors->any())<p class="form-error" role="alert">{{ $errors->first() }}</p>@endif
    <div class="retro-reservation-links">
        <a class="account-back" href="{{ route('games.index') }}#katalogus">← Vissza a játékokhoz</a>
        <a class="account-back" href="{{ route('loans.index') }}">Korábbi kölcsönzéseim →</a>
    </div>
    <div class="account-table-wrap"><table class="account-table">
        <thead><tr><th>Játék</th><th>Foglalás dátuma</th><th>Átvétel határideje</th><th>Állapot</th><th>Művelet</th></tr></thead>
        <tbody>
        @forelse($reservations as $reservation)
            <tr>
                <td><strong>{{ $reservation->title }}</strong><small>{{ $reservation->genre }}</small></td>
                <td>{{ \Carbon\Carbon::parse($reservation->reserved_at)->timezone('Europe/Budapest')->format('Y.m.d. H:i') }}</td>
                <td>{{ \Carbon\Carbon::parse($reservation->expires_at)->timezone('Europe/Budapest')->format('Y.m.d. H:i') }}</td>
                <td><span class="retro-reservation-state retro-{{ $reservation->status }}">{{ match($reservation->status) { 'pending' => 'Lefoglalva', 'collected' => 'Átvéve', 'cancelled' => 'Lemondva', 'expired' => 'Lejárt', default => '—' } }}</span></td>
                <td>@if($reservation->status === 'pending')
                    <form action="{{ route('reservations.cancel', $reservation->id) }}" method="post" onsubmit="return confirm('Biztosan lemondod a foglalást?')">
                        @csrf <button class="btn btn-cyber-primary" type="submit">Lemondás</button>
                    </form>
                @else — @endif</td>
            </tr>
        @empty
            <tr><td colspan="5">Még nincs foglalásod. Válassz egy játékot a katalógusból!</td></tr>
        @endforelse
        </tbody>
    </table></div>
    <div class="account-pages">{{ $reservations->links() }}</div>
</div></section>
@endsection
