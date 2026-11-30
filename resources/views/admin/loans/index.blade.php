@extends('admin.layout')
@section('title','Kölcsönzések – Retro Control')
@section('content')
<h1>Kölcsönzések kezelése</h1>
<p class="muted">Az adminisztrátor itt zárhatja le a visszahozott játékok kölcsönzését.</p>
<div class="retro24-live-header">
  <span class="retro24-live-pill"><span class="retro24-pulse" aria-hidden="true"></span> AJAX / 4 mp</span>
  <span id="retro24-live-status">Automatikus frissítés bekapcsolva</span>
  <span id="retro24-live-change" aria-live="polite"></span>
</div>
<style>
.retro24-live-header{display:flex;align-items:center;flex-wrap:wrap;gap:12px 18px;padding:11px 16px;margin:15px 0 2px;background:#0a2225;border:1px solid #2d645a;border-radius:12px;color:#b1d9c8;font-size:13px}
.retro24-live-pill{font-weight:800;letter-spacing:.06em;color:#61fcb2;display:inline-flex;gap:9px;align-items:center}
.retro24-pulse{width:9px;height:9px;border-radius:50%;background:#57f4a4;box-shadow:0 0 0 4px #57f4a422,0 0 11px #57f4a466}
#retro24-live-change{color:#5cffb3;font-weight:700}
#retro24-live-status.retro24-error{color:#ffb6aa}
</style>
<div class="panel tablewrap"><table><thead><tr><th>Játék</th><th>Játékos</th><th>Kölcsönzés ideje</th><th>Állapot</th><th>Művelet</th></tr></thead><tbody id="retro24-live-rows">
@forelse($loans as $loan)
<tr><td><strong>{{ $loan->title }}</strong></td><td>{{ $loan->name }}<small>{{ $loan->email }}</small></td>
<td>{{ \Carbon\Carbon::parse($loan->borrowed_at)->timezone('Europe/Budapest')->format('Y.m.d. H:i') }}</td>
<td><span class="badge {{ $loan->returned_at ? 'green' : 'orange' }}">{{ $loan->returned_at ? 'Visszahozva' : 'Kikölcsönözve' }}</span></td>
<td>@if(!$loan->returned_at)<form method="post" action="{{ route('retro.admin.loans.close', $loan->id) }}" onsubmit="return confirm('Biztosan visszavették a játékot?')">@csrf<button class="button" type="submit">Visszahozás rögzítése</button></form>@else — @endif</td></tr>
@empty<tr><td colspan="5">Még nincs kölcsönzés.</td></tr>@endforelse
</tbody></table></div>
<div class="pager" id="retro24-live-pager">{{ $loans->links() }}</div>
<script defer src="{{ asset('js/retro-admin-loans-24.js') }}?v=2401"></script>
@endsection
