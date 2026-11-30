@extends('admin.layout')
@section('title','Foglalások – Retro Control')
@section('content')
<h1>Foglalások kezelése</h1>
<p>Az online foglalás 48 óráig érvényes. A fizikai lemez átvételekor itt indítható a tényleges kölcsönzés. Ez az oldal átmeneti; azonos műveletek a Java-admin API-n is elérhetők.</p>
@if(session('message'))<div class="panel">{{ session('message') }}</div>@endif
@if($errors->any())<div class="panel" style="border-color:#e48b69">{{ $errors->first() }}</div>@endif
<div class="panel tablewrap"><table>
    <thead><tr><th>Játék</th><th>Játékos</th><th>Foglalás</th><th>Átvételig</th><th>Állapot</th><th>Művelet</th></tr></thead>
    <tbody>
    @forelse($reservations as $row)
        <tr>
            <td>{{ $row->title }}</td><td>{{ $row->name }}<br><small>{{ $row->email }}</small></td>
            <td>{{ \Carbon\Carbon::parse($row->reserved_at)->timezone('Europe/Budapest')->format('Y.m.d. H:i') }}</td>
            <td>{{ \Carbon\Carbon::parse($row->expires_at)->timezone('Europe/Budapest')->format('Y.m.d. H:i') }}</td>
            <td>{{ match($row->status) { 'pending' => 'Lefoglalva', 'collected' => 'Átvéve', 'expired' => 'Lejárt', 'cancelled' => 'Lemondva', default => '—' } }}</td>
            <td>@if($row->status === 'pending')
                <div class="actions">
                  <form method="post" action="{{ route('retro.admin.reservations.collect', $row->id) }}">@csrf
                     <button class="button" type="submit">Lemez átadása</button></form>
                  <form method="post" action="{{ route('retro.admin.reservations.cancel', $row->id) }}">@csrf
                     <button class="button secondary" type="submit">Lemondás</button></form>
                </div>
                @else — @endif
            </td>
        </tr>
    @empty
        <tr><td colspan="6">Nincs foglalás.</td></tr>
    @endforelse
    </tbody>
</table></div>
<div class="pager">{{ $reservations->links() }}</div>
@endsection
