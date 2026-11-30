@extends('layouts.app')

@section('title', $game->title . ' – Retro Játék Kölcsönző')

@section('content')
<section class="details-section">
    <div class="wrap">
        <a class="back-link" href="{{ route('games.index') }}#katalogus">← Vissza a játékkatalógushoz</a>
        <div class="details-grid">
            <div class="details-poster">
                @include('games._cover', ['game' => $game, 'large' => true])
            </div>
            <div class="details-info">
                <div class="section-kicker">JÁTÉK ADATLAPJA</div>
                <h1>{{ $game->title }}<span class="orange-dot">.</span></h1>
                <span data-retro-live-id="{{ $game->id }}" data-retro-live-format="detail" class="status retro-{{ $retroStatus['status'] ?? 'available' }} {{ ($retroStatus['is_available'] ?? false) ? 'available' : 'loaned' }} status-big">● {{ $retroStatus['status_text'] ?? 'Elérhető' }}</span>
                <dl class="game-facts">
                    <div><dt>Műfaj</dt><dd>{{ $game->genre ?: 'Nincs megadva' }}</dd></div>
                    <div><dt>Platform</dt><dd>{{ $game->platform ?: 'Nincs megadva' }}</dd></div>
                    <div><dt>Megjelenési év</dt><dd>{{ $game->release_year ?: 'Nincs megadva' }}</dd></div>
                    @if ($game->publisher)<div><dt>Kiadó</dt><dd>{{ $game->publisher }}</dd></div>@endif
                </dl>
                @if ($game->description)
                    <div class="detail-copy"><h2>Ismertető</h2><p>{{ $game->description }}</p></div>
                @endif
                @if ($game->minimum_requirements)
                    <div class="detail-copy"><h2>Minimum gépigény</h2><p>{{ $game->minimum_requirements }}</p></div>
                @endif
                {{-- SteamDB: csak link, nem ágyazunk be és nem tárolunk külső képeket. --}}
                @php
                    $steamdbAppId = config('retro_steamdb.games.' . $game->title);
                    // A manuálisan mentett URL elsőbbséget élvez a cím-alapú SteamDB-kereséssel szemben.
                    $manualSteamLink = $game->steam_url ?: null;
                    $steamdbLink = $manualSteamLink ?: ($steamdbAppId
                        ? 'https://steamdb.info/app/' . (int) $steamdbAppId . '/'
                        : config('retro_steamdb.search_base', 'https://steamdb.info/search/?a=app&q=') . rawurlencode($game->title));
                @endphp
                <div class="detail-copy" aria-label="Külső játékadatok">
                    <h2>Képek és további információk</h2>
                    <p>A játék részletes adatai külső Steam vagy SteamDB oldalon tekinthetők meg.</p>
                    <a class="btn btn-blue" href="{{ $steamdbLink }}" target="_blank" rel="noopener noreferrer nofollow external">
                        {{ $manualSteamLink ? 'Játék megnyitása a Steam / SteamDB oldalon ↗' : ($steamdbAppId ? 'Játék adatlapja a SteamDB-n ↗' : 'Játék keresése a SteamDB-n ↗') }}
                    </a>
                    <p class="small-note">
                        @if ($manualSteamLink)
                            Az adminisztrátor által megadott külső játékadatlapra mutató hivatkozás.
                        @elseif ($steamdbAppId)
                            Ellenőrzött játékadatlapra mutató külső hivatkozás.
                        @else
                            A hivatkozás keresési találatokat nyit meg. Nem biztos, hogy ez a játék megtalálható a SteamDB-n; ellenőrizd a megfelelő kiadást.
                        @endif
                        Nem töltünk le és nem jelenítünk meg külső játékborítókat ezen az oldalon.
                    </p>
                </div>
                <div class="loan-action-box">
                    <h2>Játék lefoglalása</h2>
                    @if($errors->has('game'))<p class="form-error" role="alert">{{ $errors->first('game') }}</p>@endif
                    <div data-retro-live-only-available @unless($retroStatus['is_available'] ?? false) style="display:none" @endunless>
                        @auth
                            <p>A játékból egy példány van. A foglalás 48 óráig érvényes, az átvételt az adminisztrátor rögzíti.</p>
                            @if(!auth()->user()->is_admin && !auth()->user()->is_suspended && !auth()->user()->is_deleted)
                            <form method="post" action="{{ route('reservations.store', $game) }}">@csrf
                                <button class="btn btn-cyber-primary" type="submit">Lefoglalom (48 óra)</button>
                            </form>
                            @endif
                        @else
                            <p>A kölcsönzéshez bejelentkezés szükséges.</p>
                            <a class="btn btn-cyber-primary" href="{{ route('login') }}">Bejelentkezés a foglaláshoz →</a>
                        @endauth
                    </div>
                    <div data-retro-live-only-unavailable @if($retroStatus['is_available'] ?? false) style="display:none" @endif>
                        <p data-retro-live-unavailable-text>Ez a játék most nem foglalható: {{ $retroStatus['status_text'] ?? 'Nem elérhető' }}.</p>
                    </div>
                </div>
            </div>
        </div>
    </div>
</section>
<script defer src="{{ asset('js/retro-live-23.js') }}?v=2701" data-retro-live-url="{{ route('games.live-status') }}"></script>
@endsection
