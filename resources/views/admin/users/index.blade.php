@extends('admin.layout')
@section('title','Felhasználók – Retro Control')
@section('content')
<div class="top-actions" style="justify-content:space-between">
    <h1>Regisztrált felhasználók</h1>
    <span class="badge green">{{ $users->total() }} játékos</span>
</div>
<p class="muted">Az utolsó aktivitás a bejelentkezett felhasználó műveleteiből, legfeljebb ötpercenként frissül. Nem azonos az utolsó bejelentkezéssel.</p>
<section class="panel">
    <form method="get" action="{{ route('retro.admin.users.index') }}" class="top-actions">
        <input name="q" type="search" value="{{ $query }}" maxlength="120" style="max-width:380px" placeholder="Név vagy e-mail-cím">
        <button class="button" type="submit">Keresés</button>
    </form>
</section>
<section class="panel tablewrap">
<table>
    <thead><tr><th>Név / e-mail</th><th>Regisztráció</th><th>Utolsó bejelentkezés</th><th>Utolsó aktivitás</th><th>Aktív kölcsönzés</th><th>Állapot</th><th></th></tr></thead>
    <tbody>
    @forelse($users as $user)
        <tr>
            <td><strong>{{ $user->name }}</strong><small>{{ $user->email }}</small></td>
            <td>{{ $user->created_at ? $user->created_at->timezone('Europe/Budapest')->format('Y.m.d. H:i') : '—' }}</td>
            <td>{{ $user->last_login_at ? \Carbon\Carbon::parse($user->last_login_at)->timezone('Europe/Budapest')->format('Y.m.d. H:i') : 'Nincs adat' }}</td>
            <td>{{ $user->last_seen_at ? \Carbon\Carbon::parse($user->last_seen_at)->timezone('Europe/Budapest')->format('Y.m.d. H:i') : 'Még nincs adat' }}</td>
            <td>{{ $activeLoanCounts[$user->id] ?? 0 }}</td>
            <td><span class="badge {{ $user->is_suspended ? 'orange' : 'green' }}">{{ $user->is_suspended ? 'Letiltva' : 'Aktív' }}</span></td>
            <td><a class="button secondary" href="{{ route('retro.admin.users.show', $user) }}">Megnyitás</a></td>
        </tr>
    @empty
        <tr><td colspan="7">Nincs ilyen játékos.</td></tr>
    @endforelse
    </tbody>
</table>
</section>
<div class="pager">{{ $users->links() }}</div>
@endsection
