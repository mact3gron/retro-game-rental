@extends('admin.layout')
@section('title',$game->exists ? 'Játék szerkesztése – Retro Control' : 'Új játék – Retro Control')
@section('content')
<h1>{{ $game->exists ? 'Játék szerkesztése' : 'Új játék felvétele' }}</h1>
<p class="muted">A borító automatikusan a műfaj alapján jelenik meg. A kölcsönzési állapotot a kölcsönzési rendszer kezeli.</p>
<div class="panel">
<form method="post" action="{{ $game->exists ? route('retro.admin.games.update', $game) : route('retro.admin.games.store') }}">@csrf
@if($game->exists) @method('PUT') @endif
<div class="formgrid">
    <div class="full"><label for="title">Játék címe *</label><input id="title" name="title" required maxlength="255" value="{{ old('title', $game->title) }}"></div>
    <div><label for="genre">Műfaj</label><input id="genre" name="genre" maxlength="255" value="{{ old('genre', $game->genre) }}"></div>
    <div><label for="platform">Platform</label><input id="platform" name="platform" maxlength="255" value="{{ old('platform', $game->platform) }}" placeholder="PC / Windows"></div>
    <div><label for="release_year">Megjelenési év</label><input id="release_year" name="release_year" type="number" min="1970" max="2100" value="{{ old('release_year', $game->release_year) }}"></div>
    <div><label for="publisher">Kiadó</label><input id="publisher" name="publisher" maxlength="255" value="{{ old('publisher', $game->publisher) }}"></div>
    <div class="full"><label for="description">Rövid leírás</label><textarea id="description" name="description" maxlength="3000">{{ old('description', $game->description) }}</textarea></div>
    <div class="full"><label for="minimum_requirements">Minimum gépigény</label><textarea id="minimum_requirements" name="minimum_requirements" maxlength="3000">{{ old('minimum_requirements', $game->minimum_requirements) }}</textarea></div>
    <div class="full"><label for="steam_url">Steam / SteamDB hivatkozás</label><input id="steam_url" name="steam_url" type="url" maxlength="2048" placeholder="https://store.steampowered.com/app/..." value="{{ old('steam_url', $game->steam_url) }}"><small>Nem kötelező. Csak Steam Store, Steam Help vagy SteamDB HTTPS-hivatkozás adható meg.</small></div>
</div>
<div class="top-actions" style="margin-top:18px"><button class="button" type="submit">{{ $game->exists ? 'Módosítás mentése' : 'Játék hozzáadása' }}</button><a class="button secondary" href="{{ route('retro.admin.games.index') }}">Mégse</a></div>
</form></div>
@endsection
