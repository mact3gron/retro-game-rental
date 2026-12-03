@extends('layouts.app')
@section('title', 'Profilom – Retro Játék Kölcsönző')
@section('content')
<link rel="stylesheet" href="{{ asset('css/retro-password-18.css') }}?v=1801">
<script src="{{ asset('js/retro-password-18.js') }}?v=1801" defer></script>
<link rel="stylesheet" href="{{ asset('css/retro-profile-settings-16.css') }}?v=1601">
<section class="account-shell profile-page">
    <div class="account-card account-wide">
        <span class="account-kicker">JÁTÉKOS PROFIL</span>
        <h1>Profilom</h1>
        <div class="retro-profile-data">
            <div><span>Név</span><strong>{{ $player->name }}</strong></div>
            <div><span>E-mail-cím</span><strong>{{ $player->email }}</strong></div>
        </div>

        <section class="retro-profile-section retro-settings" id="adatok" aria-labelledby="profil-adatok">
            <h2 id="profil-adatok">Személyes adatok módosítása</h2>
            <p>Az adatok módosítását a jelenlegi jelszavaddal kell megerősítened.</p>
            @if ($errors->details->any())<div class="retro-settings-error" role="alert">{{ $errors->details->first() }}</div>@endif
            <form action="{{ route('profile.update.details') }}" method="post" class="retro-settings-form">
                @csrf @method('PUT')
                <div class="retro-settings-grid">
                    <div><label for="profile-name">Név</label><input id="profile-name" name="name" value="{{ old('name', $player->name) }}" required minlength="2" maxlength="120" autocomplete="name"></div>
                    <div><label for="profile-email">E-mail-cím</label><input id="profile-email" name="email" type="email" value="{{ old('email', $player->email) }}" required maxlength="255" autocomplete="email"></div>
                </div>
                <label for="details-password">Jelenlegi jelszó</label>
                <input id="details-password" name="details_password" type="password" required autocomplete="current-password">
                <button class="btn btn-cyber-primary" type="submit">Adataim mentése</button>
            </form>
        </section>

        <section class="retro-profile-section retro-settings" id="jelszo" aria-labelledby="profil-jelszo">
            <h2 id="profil-jelszo">Jelszó módosítása</h2>
            <p>Az új jelszó legalább 10 karakter hosszú legyen. A módosítás után ismét be kell jelentkezned.</p>
            @if ($errors->passwordChange->any())<div class="retro-settings-error" role="alert">{{ $errors->passwordChange->first() }}</div>@endif
            <form action="{{ route('profile.update.password') }}" method="post" class="retro-settings-form">
                @csrf @method('PUT')
                <label for="old-password">Jelenlegi jelszó</label>
                <input id="old-password" name="old_password" type="password" required autocomplete="current-password">
                <label for="new-password">Új jelszó</label>
                <input id="new-password" name="password" type="password" required minlength="10" autocomplete="new-password">
                <label for="confirm-password">Új jelszó újra</label>
                <input id="confirm-password" name="password_confirmation" type="password" required minlength="10" autocomplete="new-password">
                <button class="btn btn-cyber-primary" type="submit">Jelszó megváltoztatása</button>
            </form>
        </section>

        <section class="retro-profile-section retro-settings retro-delete-panel" id="fiok-torles" aria-labelledby="profil-torles">
            <h2 id="profil-torles">Felhasználói fiók törlése</h2>
            <p>A törlés nem vonható vissza. Az üzeneteid törlődnek, a belépésed megszűnik. Ha vannak korábbi, lezárt kölcsönzéseid, azok névtelenített előzményként megmaradnak.</p>
            <p><strong>Aktív kölcsönzés esetén a fiók nem törölhető.</strong> Előbb az adminisztrátornak rögzítenie kell a visszahozást.</p>
            @if ($errors->deleteAccount->any())<div class="retro-settings-error" role="alert">{{ $errors->deleteAccount->first() }}</div>@endif
            <form action="{{ route('profile.destroy') }}" method="post" class="retro-settings-form" onsubmit="return confirm('Biztosan végleg meg szeretnéd szüntetni a fiókodat?')">
                @csrf @method('DELETE')
                <label for="delete-password">Jelenlegi jelszó</label>
                <input id="delete-password" name="delete_password" type="password" required autocomplete="current-password">
                <label for="delete-confirm">Megerősítés: írd be, hogy TORLES</label>
                <input id="delete-confirm" name="delete_confirm" required pattern="TORLES" autocomplete="off" maxlength="6">
                <button class="retro-delete-button" type="submit">Fiókom végleges törlése</button>
            </form>
        </section>

        <section class="retro-profile-section" aria-labelledby="profil-kolcsonzesek">
            <h2 id="profil-kolcsonzesek">Saját kölcsönzéseim</h2>
            <div class="account-table-wrap">
                <table class="account-table">
                    <thead><tr><th>Játék</th><th>Kölcsönzés időpontja</th><th>Állapot</th></tr></thead>
                    <tbody>
                    @forelse ($loans as $loan)
                        <tr>
                            <td><strong>{{ $loan->title }}</strong></td>
                            <td>{{ \Carbon\Carbon::parse($loan->borrowed_at)->timezone('Europe/Budapest')->format('Y.m.d. H:i') }}</td>
                            <td><span class="account-pill {{ $loan->returned_at ? 'is-returned' : 'is-active' }}">{{ $loan->returned_at ? 'Visszahozva' : 'Kikölcsönözve' }}</span></td>
                        </tr>
                    @empty
                        <tr><td colspan="3">Még nincs kölcsönzésed.</td></tr>
                    @endforelse
                    </tbody>
                </table>
            </div>
            <div class="account-pages">{{ $loans->links() }}</div>
            <a class="account-back" href="{{ route('loans.index') }}">Összes kölcsönzésem →</a>
        </section>

        <section class="retro-profile-section" id="uzenet" aria-labelledby="profil-uzenet">
            <h2 id="profil-uzenet">Üzenet az adminisztrátornak</h2>
            <p>Írj rövid üzenetet a kölcsönző adminisztrátorának.</p>
            @error('body')<div class="form-error" role="alert">{{ $message }}</div>@enderror
            <form method="post" action="{{ route('profile.message') }}">
                @csrf
                <label for="body">Üzenet</label>
                <textarea name="body" id="body" minlength="3" maxlength="2000" rows="6" required placeholder="Ide írd az üzeneted...">{{ old('body') }}</textarea>
                <p class="retro-char-note">Legfeljebb 2000 karakter.</p>
                <button class="btn btn-cyber-primary retro-send-button" type="submit">Üzenet elküldése</button>
            </form>
        </section>
        <section class="retro-profile-section" aria-labelledby="profil-beszelgetesek">
            <h2 id="profil-beszelgetesek">Üzeneteim és adminválaszok</h2>
            <p>Az adminisztrátortól érkező válaszok itt jelennek meg, nem e-mailben.</p>
            @forelse($messages as $item)
                <article class="retro-message-card">
                    <div><strong>{{ $item->sender_role === 'admin' ? 'Adminisztrátor' : 'Te' }}</strong>
                    <small style="margin-left:12px">{{ \Carbon\Carbon::parse($item->created_at)->timezone('Europe/Budapest')->format('Y.m.d. H:i') }}</small></div>
                    <div class="retro-formatted-message" style="overflow-wrap:anywhere">
                {!! \Illuminate\Support\Str::markdown($item->body, ['html_input' => 'strip', 'allow_unsafe_links' => false]) !!}
            </div>
                </article>
            @empty
                <p>Jelenleg nincs üzeneted.</p>
            @endforelse
            <div class="account-pages">{{ $messages->links() }}</div>
        </section>
        <p class="retro-privacy-note">Az oldal oktatási célból a regisztráció és az utolsó bejelentkezés idejét, az utolsó aktivitást és a belépési IP-címet tárolja. Ezeket csak az adminisztrátor láthatja. Az aktivitás ideje körülbelül 5 perces pontosságú.</p>
        <p><a class="account-back" href="{{ route('games.index') }}#katalogus">← Vissza a játékokhoz</a></p>
    </div>
</section>
@endsection
