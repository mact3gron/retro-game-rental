@php
    // Saját, műfajra szabott grafika – nincs külső kép vagy API-kérés.
    $genre = \Illuminate\Support\Str::lower((string) ($game->genre ?? ''));
    $theme = match (true) {
        \Illuminate\Support\Str::contains($genre, 'verseny') => 'racing',
        \Illuminate\Support\Str::contains($genre, 'fps') => 'fps',
        \Illuminate\Support\Str::contains($genre, 'stratégia') => 'strategy',
        \Illuminate\Support\Str::contains($genre, 'szerepjáték') => 'rpg',
        \Illuminate\Support\Str::contains($genre, 'szimuláció') => 'simulation',
        \Illuminate\Support\Str::contains($genre, 'sport') => 'sport',
        \Illuminate\Support\Str::contains($genre, 'logikai') => 'puzzle',
        \Illuminate\Support\Str::contains($genre, 'platform') => 'platform',
        \Illuminate\Support\Str::contains($genre, 'kaland') => 'adventure',
        \Illuminate\Support\Str::contains($genre, 'akció') => 'action',
        default => 'classic',
    };
@endphp
<div class="game-cover generated-art art-{{ $theme }} cover-tone-{{ $game->id % 6 }} {{ $large ?? false ? 'cover-large' : '' }}" style="--art-tilt: {{ ($game->id % 9) - 4 }}deg">
    <span class="art-topline" aria-hidden="true">M A C T 3 G R O N <span>R E T R O</span></span>
    <span class="art-halo" aria-hidden="true"></span>
    <span class="art-symbol" aria-hidden="true">
        <svg viewBox="0 0 120 120" xmlns="http://www.w3.org/2000/svg" fill="none" stroke="currentColor" stroke-width="5" stroke-linecap="round" stroke-linejoin="round">
            @switch($theme)
                @case('racing')
                    <path d="M18 72h85l-12-24-16-9H44L29 51z M12 72h96"/><path d="M37 51h48M27 72v9h17M75 81h18"/><circle cx="34" cy="82" r="11"/><circle cx="88" cy="82" r="11"/>
                    @break
                @case('fps')
                    <circle cx="60" cy="60" r="34"/><circle cx="60" cy="60" r="13"/><path d="M60 10v33M60 77v33M10 60h33M77 60h33"/>
                    @break
                @case('strategy')
                    <path d="M21 99V42h15V25h15v17h18V25h15v17h15v57z M16 99h88"/><path d="M49 99V70q11-14 22 0v29 M34 57h9m34 0h9"/>
                    @break
                @case('rpg')
                    <path d="M60 11 96 25v36c0 24-17 38-36 48-19-10-36-24-36-48V25z"/><path d="M60 31v52M44 53h32M60 24v6M51 83h18"/>
                    @break
                @case('simulation')
                    <circle cx="60" cy="60" r="27"/><circle cx="60" cy="60" r="10"/><path d="M60 12v20M60 88v20M12 60h20M88 60h20M26 26l14 14m40 40 14 14M26 94l14-14m40-40 14-14"/>
                    @break
                @case('sport')
                    <circle cx="60" cy="60" r="44"/><path d="m60 35 21 14-8 23H47l-8-23z M60 35l-7-17M81 49l19-3M73 72l13 21M47 72 34 93M39 49l-19-3"/>
                    @break
                @case('puzzle')
                    <path d="M23 23h30v12c-12-9-18 13-4 15h4v17H40c8 11-13 17-16 4v-4H23z"/><path d="M53 23h44v44H84c9-10-13-17-16-4v4H53M53 67v30h44V67"/>
                    @break
                @case('platform')
                    <path d="M12 99h96M16 80h31V68H16z M67 56h37V44H67z M29 31h36V19H29z"/><circle cx="55" cy="77" r="7"/>
                    @break
                @case('adventure')
                    <circle cx="60" cy="60" r="42"/><path d="m60 22 15 38-15 38-15-38z M60 35v50M22 60h76"/><circle cx="60" cy="60" r="5"/>
                    @break
                @case('action')
                    <path d="M69 10 31 62h27l-10 48 41-61H61z"/>
                    @break
                @default
                    <rect x="19" y="40" width="82" height="48" rx="20"/><path d="M38 64h25m-12-12v24"/><circle cx="79" cy="58" r="5"/><circle cx="88" cy="72" r="5"/>
            @endswitch
        </svg>
    </span>
    <span class="art-bottom">
        <span class="cover-type">{{ $game->genre ?: 'Retro játék' }}</span>
        <strong class="cover-title">{{ $game->title }}</strong>
        <span class="cover-tag">PC COLLECTION&nbsp; / &nbsp;{{ $game->release_year ?: 'CLASSIC' }}</span>
    </span>
</div>
