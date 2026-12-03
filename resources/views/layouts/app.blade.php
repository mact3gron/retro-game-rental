<!doctype html>
<html lang="hu">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <meta name="theme-color" content="#061612">
    <title>@yield('title', 'Retro Játék Kölcsönző')</title>
    <link rel="icon" type="image/x-icon" href="{{ asset('favicon.ico') }}?v=2401">
    <link rel="icon" type="image/svg+xml" href="{{ asset('retro-favicon.svg') }}?v=2401">

    <script src="{{ asset('js/retro-tab.js') }}?v=2401" defer></script>

    <link rel="stylesheet" href="{{ asset('css/retro.css') }}?v=10">
    <link rel="stylesheet" href="{{ asset('css/retro-cyber-11.css') }}?v=11">
    <link rel="stylesheet" href="{{ asset('css/retro-reference-12.css') }}?v=1202">
    <link rel="stylesheet" href="{{ asset('css/retro-account-13.css') }}?v=1301">
    <link rel="stylesheet" href="{{ asset('css/retro-profile-14.css') }}?v=1401">
    <link rel="stylesheet" href="{{ asset('css/retro-reservations-27.css') }}?v=2701">
</head>
<body>
    <header class="site-header retro-cyber-header {{ request()->routeIs('home', 'games.index') ? 'reference-floating-header' : '' }}">
        <div class="wrap nav-bar retro-cyber-nav">
            <a class="brand cyber-brand reference-brand" href="{{ route('home') }}" aria-label="Retro Játék Kölcsönző – főoldal">
                <span class="brand-mark" aria-hidden="true">
                    <svg viewBox="0 0 42 30" width="39" height="30" fill="none" stroke="currentColor" stroke-width="2.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                        <path d="M12 7h18c5 0 7 3 8 8l2 8c1 4-4 7-7 4l-7-6H16l-7 6c-3 3-8 0-7-4l2-8c1-5 3-8 8-8Z"/>
                        <path d="M11 13v9M6.5 17.5h9"/><circle cx="29" cy="13.5" r="1" fill="currentColor" stroke="none"/><circle cx="33" cy="18" r="1" fill="currentColor" stroke="none"/>
                    </svg>
                </span>
                <span>Retro Játék <b>Kölcsönző</b></span>
            </a>
            <nav class="site-nav cyber-site-nav reference-nav" aria-label="Főmenü">
                <a class="nav-link {{ request()->routeIs('home') ? 'active' : '' }}" href="{{ route('home') }}"><span aria-hidden="true">⌂</span> Főoldal</a>
                <a class="nav-link {{ request()->routeIs('games.*') ? 'active' : '' }}" href="{{ route('games.index') }}#katalogus"><span aria-hidden="true">▣</span> Játékok</a>
                @auth
                    @if(auth()->user()->is_admin)
                        <a class="nav-link {{ request()->routeIs('retro.admin.reservations.*') ? 'active' : '' }}" href="{{ route('retro.admin.reservations.index') }}"><span aria-hidden="true">◈</span> Foglalások kezelése</a>
                    @else
                        <a class="nav-link {{ request()->routeIs('reservations.*') ? 'active' : '' }}" href="{{ route('reservations.index') }}"><span aria-hidden="true">◈</span> Foglalásaim</a>
                    @endif
                @else
                    <a class="nav-link" href="{{ route('login') }}"><span aria-hidden="true">◈</span> Foglalásaim</a>
                @endauth
                @auth
                    @if(auth()->user()->is_admin)
                        <a class="nav-link {{ request()->routeIs('retro.admin.loans.*') ? 'active' : '' }}" href="{{ route('retro.admin.loans.index') }}"><span aria-hidden="true">▤</span> Kölcsönzések kezelése</a>
                    @else
                        <a class="nav-link {{ request()->routeIs('loans.*') ? 'active' : '' }}" href="{{ route('loans.index') }}"><span aria-hidden="true">▤</span> Kölcsönzéseim</a>
                    @endif
                @else
                    <a class="nav-link" href="{{ route('login') }}"><span aria-hidden="true">▤</span> Kölcsönzéseim</a>
                @endauth
                <a class="nav-link" href="{{ auth()->check() && !auth()->user()->is_admin ? route('profile.show') . '#uzenet' : route('home') . '#kapcsolat' }}"><span aria-hidden="true">✉</span> Kapcsolat</a>
            </nav>
            <div class="account-actions cyber-account reference-account" aria-label="Felhasználói fiók">
                <a class="header-search" href="{{ route('games.index') }}#katalogus" aria-label="Játék keresése" title="Játék keresése">
                    <svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" aria-hidden="true"><circle cx="11" cy="11" r="7"/><path d="m16 16 5 5"/></svg>
                </a>
                @auth
                    @if(auth()->user()->is_admin)
                        <a class="btn btn-outline cyber-login" href="{{ route('retro.admin.dashboard') }}">Adminpanel</a>
                    @else
                        <a class="btn btn-outline cyber-login" href="{{ route('profile.show') }}">Profilom</a>
                    @endif
                    <form action="{{ route('logout') }}" method="post" class="logout-inline">@csrf<button type="submit" class="btn btn-blue cyber-register reference-register">Kilépés</button></form>
                @else
                    <a class="btn btn-outline cyber-login" href="{{ route('login') }}">Bejelentkezés</a>
                    <a class="btn btn-blue cyber-register reference-register" href="{{ route('register') }}">Regisztráció</a>
                @endauth
            </div>
        </div>
    </header>

    <main>
        @if(session('message'))<div class="retro-flash" role="status">{{ session('message') }}</div>@endif
        @yield('content')
    </main>

    <footer class="site-footer" id="kapcsolat">
        <div class="wrap footer-row" id="nevjegy">
            <div><strong>🎮 Retro Játék <em>Kölcsönző</em></strong><small>Játékok, amikre mindig emlékezni fogunk!</small></div>
            <div class="footer-center">Főoldal &nbsp; | &nbsp; Játékok &nbsp; | &nbsp; Névjegy &nbsp; | &nbsp; <a href="{{ route('retro.admin.login') }}">Admin</a><br>
                <small><strong>Oktatási célú, nem kereskedelmi vizsgaprojekt.</strong> Ez nem valódi játékkölcsönző, a kölcsönzések bemutató jellegűek. Kérjük, az oldalt ennek megfelelően kezeljék. A játékcímek a jogosultjaikhoz tartoznak; a projekt nem áll kapcsolatban a kiadókkal.</small>
            </div>
            <span class="footer-meta">Laravel · MySQL<small class="designer-signature">designed by mact3gron</small><small class="cover-credit">Saját készítésű, műfaj szerinti kártyagrafikák</small></span>
        </div>
    </footer>
</body>
</html>
