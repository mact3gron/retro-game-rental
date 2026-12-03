@extends('admin.layout')
@section('title', $user->name . ' – Retro Control')
@section('content')
<p><a href="{{ route('retro.admin.users.index') }}">← Felhasználók</a></p>
<h1>{{ $user->name }}</h1>
<div class="panel">
    <h2>Fiókadatok</h2>
    <p><strong>E-mail:</strong> {{ $user->email }}</p>
    <p><strong>Regisztráció:</strong> {{ $user->created_at ? $user->created_at->timezone('Europe/Budapest')->format('Y.m.d. H:i') : '—' }}</p>
    <p><strong>Utolsó bejelentkezés:</strong> {{ $user->last_login_at ? \Carbon\Carbon::parse($user->last_login_at)->timezone('Europe/Budapest')->format('Y.m.d. H:i') : 'Nincs adat' }}</p>
    <p><strong>Utolsó aktivitás:</strong> {{ $user->last_seen_at ? \Carbon\Carbon::parse($user->last_seen_at)->timezone('Europe/Budapest')->format('Y.m.d. H:i') : 'Még nincs adat' }}</p>
    <p><strong>Utolsó belépési IP:</strong> {{ $user->last_login_ip ?: 'Nincs adat' }}</p>
    <p><strong>Kölcsönzések:</strong> összesen {{ $totalLoans }}, ebből {{ $activeLoans }} aktív</p>
    <p><strong>Fiók:</strong> {{ $user->is_suspended ? 'Letiltva' : 'Aktív' }}</p>
    <form method="post" action="{{ route('retro.admin.users.toggle', $user) }}">
        @csrf
        <button class="button {{ $user->is_suspended ? '' : 'danger' }}" type="submit">{{ $user->is_suspended ? 'Fiók engedélyezése' : 'Fiók letiltása' }}</button>
    </form>
    <p class="muted">A letiltott játékos nem tud belépni. Ha már bejelentkezett, a következő kéréskor kijelentkeztetjük.</p>
</div>
<div class="panel" id="uzenetek">
    <h2>Üzenet küldése</h2>
    <p class="muted">Belső üzenet: a játékos a Profilom oldalán látja majd. Nem e-mail.</p>
    <form method="post" action="{{ route('retro.admin.users.message', $user) }}">
        @csrf
        <label for="body">Üzenet</label>
        <textarea id="body" name="body" minlength="3" maxlength="2000" required>{{ old('body') }}</textarea>
        <p><button class="button" type="submit">Üzenet küldése</button></p>
    </form>
    <h2>Korábbi üzenetek</h2>
    @forelse($messages as $item)
        <article style="padding:14px 0;border-bottom:1px solid #28594e">
            <strong>{{ $item->sender_role === 'admin' ? 'Adminisztrátor' : $user->name }}</strong>
            <small style="margin-left:12px">{{ \Carbon\Carbon::parse($item->created_at)->timezone('Europe/Budapest')->format('Y.m.d. H:i') }}</small>
            <div class="retro-formatted-message" style="overflow-wrap:anywhere">
                {!! \Illuminate\Support\Str::markdown($item->body, ['html_input' => 'strip', 'allow_unsafe_links' => false]) !!}
            </div>
        </article>
    @empty
        <p>Jelenleg nincs üzenet.</p>
    @endforelse
    <div class="pager">{{ $messages->links() }}</div>
</div>
<div class="panel tablewrap">
    <h2>Kölcsönzési előzmények</h2>
    <table><thead><tr><th>Játék</th><th>Kölcsönzés</th><th>Állapot</th></tr></thead><tbody>
    @forelse($loans as $loan)
        <tr><td>{{ $loan->title }}</td><td>{{ \Carbon\Carbon::parse($loan->borrowed_at)->timezone('Europe/Budapest')->format('Y.m.d. H:i') }}</td>
            <td>{{ $loan->returned_at ? 'Visszahozva' : 'Aktív' }}</td></tr>
    @empty
        <tr><td colspan="3">Nincs kölcsönzés.</td></tr>
    @endforelse
    </tbody></table>
    @if($totalLoans > 15)<p class="muted">Az utolsó 15 kölcsönzés látható.</p>@endif
</div>
<div class="panel">
    <h2>Fiók végleges törlése</h2>
    @if($totalLoans > 0)
        <p>A játékosnak kölcsönzési előzménye van. A fiók törlése az adatok épsége miatt nem lehetséges; a letiltást használhatod.</p>
    @else
        <p class="muted">A művelet visszavonhatatlan: a játékos és a teljes üzenetváltása törlődik.</p>
        <form method="post" action="{{ route('retro.admin.users.destroy', $user) }}" onsubmit="return confirm('Biztosan végleg törlöd a fiókot és az üzeneteit?')">
            @csrf @method('DELETE')
            <label for="confirm">Írd be: TORLES</label>
            <input id="confirm" name="confirm" required pattern="TORLES" autocomplete="off" style="max-width:240px">
            <p><button class="button danger" type="submit">Fiók végleges törlése</button></p>
        </form>
    @endif
</div>
@endsection
