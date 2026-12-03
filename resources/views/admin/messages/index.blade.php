@extends('admin.layout')
@section('title', 'Üzenetek – Retro Control')
@section('content')
<h1>Üzenetek</h1>
<p class="muted">Belső üzenetek a játékosok és az adminisztrátor között. Nem küldünk e-mailt.</p>
<div class="panel">
    @forelse($messages as $item)
        <article style="padding:16px 0;border-bottom:1px solid #28594e">
            <div class="top-actions" style="justify-content:space-between">
                <strong>{{ $item->sender_role === 'admin' ? 'Admin → ' . $item->name : $item->name . ' → Admin' }}</strong>
                <small>{{ \Carbon\Carbon::parse($item->created_at)->timezone('Europe/Budapest')->format('Y.m.d. H:i') }}</small>
            </div>
            <small>{{ $item->email }}</small>
            <div class="retro-formatted-message" style="overflow-wrap:anywhere">
                {!! \Illuminate\Support\Str::markdown($item->body, ['html_input' => 'strip', 'allow_unsafe_links' => false]) !!}
            </div>
            <a class="button secondary" href="{{ route('retro.admin.users.show', $item->user_id) }}#uzenetek">Beszélgetés / válasz</a>
        </article>
    @empty
        <p>Még nincs üzenet.</p>
    @endforelse
    <div class="pager">{{ $messages->links() }}</div>
</div>
@endsection
