@extends('layouts.app')

@section('title', 'Retro Játék Kölcsönző – Játékkatalógus')

@section('content')
<section class="hero cyber-hero reference-hero" aria-label="Retro Játék Kölcsönző bemutatkozás">
    <div class="hero-photo" role="presentation"></div>
    <div class="wrap hero-inner reference-hero-inner">
        <div class="hero-content reference-hero-content">
            <div class="hero-badge">RETRO JÁTÉK KÖLCSÖNZŐ</div>
            <h1 class="cyber-title">
                <span class="cyber-title-white">Retro</span>
                <span class="cyber-title-green">Játék Kölcsönző</span>
            </h1>
            <p class="cyber-tagline">Játékok, amikre mindig emlékezni fogunk!</p>

            <div class="cyber-features reference-features" aria-label="A gyűjtemény rövid bemutatása">
                <div class="cyber-feature">
                    <span class="cyber-feature-icon" aria-hidden="true"><svg viewBox="0 0 24 24" width="26" height="26" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M7.5 7h9c2.1 0 3.5 1.2 4 3.8l1 5c.7 3.2-2 4.5-4.1 2.2l-2.2-2.4H8.8l-2.2 2.4C4.5 20.3 1.8 19 2.5 15.8l1-5C4 8.2 5.4 7 7.5 7Z"/><path d="M7 10v4M5 12h4"/><circle cx="16.5" cy="10.5" r=".7" fill="currentColor" stroke="none"/><circle cx="18.6" cy="13" r=".7" fill="currentColor" stroke="none"/></svg></span>
                    <span><strong>{{ number_format($total, 0, ',', ' ') }}</strong><small>Játék a kínálatban</small></span>
                </div>
                <div class="cyber-feature">
                    <span class="cyber-feature-icon" aria-hidden="true"><svg viewBox="0 0 24 24" width="25" height="25" fill="none" stroke="currentColor" stroke-width="1.75" aria-hidden="true"><circle cx="12" cy="12" r="9.2"/><circle cx="12" cy="12" r="3.3"/><circle cx="12" cy="12" r=".7" fill="currentColor" stroke="none"/></svg></span>
                    <span><strong>Klasszikus</strong><small>PC játékok</small></span>
                </div>
                <div class="cyber-feature">
                    <span class="cyber-feature-icon" aria-hidden="true"><svg viewBox="0 0 24 24" width="25" height="25" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M8 3h8v8a4 4 0 0 1-8 0V3Z"/><path d="M8 5H4v3c0 3 2 4 5 4M16 5h4v3c0 3-2 4-5 4M12 15v4M8 21h8M9 19h6"/></svg></span>
                    <span><strong>Könnyű kezelés</strong><small>Online foglalás</small></span>
                </div>
            </div>

            <div class="hero-actions cyber-actions">
                <a class="btn btn-cyber-primary btn-hero" href="#katalogus">🎮 &nbsp;Játékok böngészése <span aria-hidden="true">→</span></a>
                <a class="btn btn-cyber-secondary btn-hero" href="#hogyan-mukodik">☷ &nbsp;Hogyan működik?</a>
            </div>
        </div>
    </div>
</section>

<div class="wrap homepage-body">
    <form class="search-panel" action="{{ route('games.index') }}#katalogus" method="get" aria-label="Játékok keresése">
        <label class="search-input"><span class="visually-hidden">Játék keresése</span>
            <span aria-hidden="true" class="search-icon">⌕</span>
            <input name="q" value="{{ $term }}" type="search" maxlength="120" placeholder="Játék keresése... (pl. Need for Speed, GTA, Warcraft...)">
        </label>
        <label class="select-field">Műfaj
            <select name="genre">
                <option value="">Összes</option>
                @foreach ($genres as $genre)
                    <option value="{{ $genre }}" @selected($selectedGenre === $genre)>{{ $genre }}</option>
                @endforeach
            </select>
        </label>
        <label class="select-field">Platform
            <select name="platform">
                <option value="">Összes</option>
                @foreach ($platforms as $platform)
                    <option value="{{ $platform }}" @selected($selectedPlatform === $platform)>{{ $platform }}</option>
                @endforeach
            </select>
        </label>
        <label class="select-field">Év
            <select name="year">
                <option value="">Összes</option>
                @foreach ($years as $year)
                    <option value="{{ $year }}" @selected($selectedYear === (string) $year)>{{ $year }}</option>
                @endforeach
            </select>
        </label>
        <button class="btn btn-blue search-submit" type="submit">Keresés</button>
    </form>

    <div class="showcase-grid">
        <aside class="panel note-panel" aria-label="Játékajánló">
            <div class="panel-heading"><h2><span class="panel-emoji">📣</span> Játékajánló</h2></div>
            @forelse ($highlights->slice(3, 3) as $game)
                <a class="teaser" href="{{ route('games.show', $game) }}">
                    <div class="teaser-thumb">@include('games._cover', ['game' => $game])</div>
                    <span class="teaser-copy"><strong>{{ $game->title }}</strong><small>{{ $game->genre }} · {{ $game->release_year }}</small></span>
                </a>
            @empty
                <p class="text-muted">Fedezd fel a teljes játékkatalógust!</p>
            @endforelse
        </aside>

        <section class="panel featured-panel" aria-label="Kiemelt játékok">
            <div class="panel-heading"><h2><span class="panel-emoji">⭐</span> Kiemelt játékok</h2><a href="#katalogus">Összes játék →</a></div>
            <div class="featured-grid">
                @foreach ($featured as $game)
                    <a class="featured-card" href="{{ route('games.show', $game) }}">
                        @include('games._cover', ['game' => $game])
                        <strong>{{ $game->title }}</strong>
                        <small>{{ $game->release_year ?: '—' }} &nbsp;|&nbsp; {{ $game->genre ?: 'Egyéb' }}</small>
                        <span data-retro-live-id="{{ $game->id }}" class="status retro-{{ $statuses[$game->id]['status'] ?? 'available' }} {{ ($statuses[$game->id]['is_available'] ?? false) ? 'available' : 'loaned' }}">● {{ $statuses[$game->id]['status_text'] ?? 'Elérhető' }}</span>
                        <span class="detail-button">◉ &nbsp;Részletek</span>
                    </a>
                @endforeach
            </div>
        </section>

        <aside class="panel genres-panel" aria-label="Népszerű műfajok">
            <div class="panel-heading"><h2><span class="panel-emoji">🎮</span> Népszerű műfajok</h2></div>
            @foreach ($genreCounts as $row)
                <a class="genre-row" href="{{ route('games.index', ['genre' => $row->genre]) }}#katalogus">
                    <span class="genre-icon">{{ ['⚔','★','◆','♟','⚙','✦','▣'][$loop->index % 7] }}</span>
                    <span class="genre-name">{{ $row->genre }}</span>
                    <span class="genre-count">{{ $row->game_count }}</span><span class="chevron">›</span>
                </a>
            @endforeach
        </aside>
    </div>

    <section class="highlights-section" aria-label="Játékok a gyűjteményből">
        <div class="section-row"><h2>🔥 &nbsp;A gyűjteményből</h2><a href="#katalogus">Összes játék →</a></div>
        <div class="highlights-grid">
            @foreach ($highlights as $game)
                <a class="highlight-card" href="{{ route('games.show', $game) }}">
                    @include('games._cover', ['game' => $game])
                    <strong>{{ $game->title }}</strong>
                    <small>{{ $game->release_year ?: '—' }} &nbsp;|&nbsp; {{ $game->genre ?: 'Egyéb' }}</small>
                    <span data-retro-live-id="{{ $game->id }}" class="status retro-{{ $statuses[$game->id]['status'] ?? 'available' }} {{ ($statuses[$game->id]['is_available'] ?? false) ? 'available' : 'loaned' }}">● {{ $statuses[$game->id]['status_text'] ?? 'Elérhető' }}</span>
                </a>
            @endforeach
        </div>
    </section>

    <section class="catalog-section" id="katalogus" aria-label="Teljes játékkatalógus">
        <div class="section-row catalog-topline">
            <div><div class="section-kicker">TELJES KÍNÁLAT</div><h2>Játékkatalógus<span class="orange-dot">.</span></h2></div>
            <div class="catalog-counter"><strong>{{ number_format($total, 0, ',', ' ') }}</strong><span>játék a katalógusban</span></div>
        </div>
        <div class="result-bar">
            <span>{{ $games->total() }} találat · {{ $games->currentPage() }} / {{ $games->lastPage() }}. oldal</span>
            @if ($term !== '' || $selectedGenre !== '' || $selectedPlatform !== '' || $selectedYear !== '')
                <a href="{{ route('games.index') }}#katalogus">Szűrők törlése ×</a>
            @else
                <span>Cím szerint rendezve</span>
            @endif
        </div>
        <div class="catalog-grid">
            @forelse ($games as $game)
                <a class="catalog-card" href="{{ route('games.show', $game) }}">
                    @include('games._cover', ['game' => $game])
                    <div class="catalog-card-body">
                        <small>{{ $game->release_year ?: '—' }} &nbsp;|&nbsp; {{ $game->genre ?: 'Egyéb' }}</small>
                        <strong>{{ $game->title }}</strong>
                        <span data-retro-live-id="{{ $game->id }}" class="status retro-{{ $statuses[$game->id]['status'] ?? 'available' }} {{ ($statuses[$game->id]['is_available'] ?? false) ? 'available' : 'loaned' }}">● {{ $statuses[$game->id]['status_text'] ?? 'Elérhető' }}</span>
                        <span class="detail-button">Részletek →</span>
                    </div>
                </a>
            @empty
                <div class="empty-state">Erre a keresésre nem találtam játékot.<br><a href="{{ route('games.index') }}#katalogus">Összes játék</a></div>
            @endforelse
        </div>
        @if ($games->hasPages())
            <nav class="pager" aria-label="Lapozás">
                @if ($games->onFirstPage())<span class="pager-disabled">← Előző</span>
                @else<a href="{{ $games->previousPageUrl() }}#katalogus">← Előző</a>@endif
                <span>{{ $games->currentPage() }} / {{ $games->lastPage() }}</span>
                @if ($games->hasMorePages())<a href="{{ $games->nextPageUrl() }}#katalogus">Következő →</a>
                @else<span class="pager-disabled">Következő →</span>@endif
            </nav>
        @endif
    </section>

    <section class="cyber-how panel" id="hogyan-mukodik" aria-labelledby="hogyan-cim">
        <h2 id="hogyan-cim">Hogyan működik?</h2>
        <p>A katalógusban megkeresheted a klasszikus játékokat, majd bejelentkezés után 48 órára lefoglalhatod őket. A tényleges kölcsönzés akkor indul, amikor az adminisztrátor átadja a fizikai lemezt.</p>
        <p class="cyber-how-note">Ez oktatási célú vizsgaprojekt, nem valódi kereskedelmi kölcsönző.</p>
    </section>
</div>
<script defer src="{{ asset('js/retro-live-23.js') }}?v=2701" data-retro-live-url="{{ route('games.live-status') }}"></script>
@endsection
