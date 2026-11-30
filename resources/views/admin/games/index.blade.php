@extends('admin.layout')
@section('title','Játékok kezelése – Retro Control')
@section('content')
<div class="top-actions" style="justify-content:space-between"><h1>Játékok kezelése</h1><a href="{{ route('retro.admin.games.create') }}" class="button">+ Új játék</a></div>
<div class="panel"><form method="get" action="{{ route('retro.admin.games.index') }}" class="top-actions"><input style="max-width:440px" name="q" type="search" maxlength="120" placeholder="Cím keresése..." value="{{ $q }}"><button class="button" type="submit">Keresés</button></form></div>
<div class="panel tablewrap"><table><thead><tr><th>ID</th><th>Cím</th><th>Műfaj</th><th>Év</th><th>Állapot</th><th>Művelet</th></tr></thead><tbody>
@forelse($games as $game)
<tr><td>{{ $game->id }}</td><td>{{ $game->title }}</td><td>{{ $game->genre ?: '—' }}</td><td>{{ $game->release_year ?: '—' }}</td><td><span class="badge {{ !$game->is_active ? 'orange' : ($game->is_available ? 'green' : 'orange') }}">{{ !$game->is_active ? 'Inaktív' : ($game->is_available ? 'Elérhető' : 'Foglalt / kikölcsönzött') }}</span></td>
<td><div class="actions"><a class="button secondary" href="{{ route('retro.admin.games.edit', $game) }}">Szerkesztés</a><form method="post" action="{{ route('retro.admin.games.active', $game) }}">@csrf @method('PATCH')
<input type="hidden" name="is_active" value="{{ $game->is_active ? 0 : 1 }}">
@if($game->is_active)<input type="hidden" name="reason" value="Adminisztrátori inaktiválás">@endif
<button class="button {{ $game->is_active ? 'danger' : 'secondary' }}" type="submit">{{ $game->is_active ? 'Inaktiválás' : 'Aktiválás' }}</button></form></div></td></tr>
@empty<tr><td colspan="6">Nincs találat.</td></tr>@endforelse
</tbody></table></div>
<div class="pager">{{ $games->links() }}</div>
@endsection
