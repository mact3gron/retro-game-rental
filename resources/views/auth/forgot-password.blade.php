@extends('layouts.app')
@section('title', 'Elfelejtett jelszó – Retro Játék Kölcsönző')
@section('content')
<section class="account-shell"><div class="account-card">
    <span class="account-kicker">JÁTÉKOS FIÓK</span>
    <h1>Elfelejtetted a jelszavad?</h1>
    <p>Írd be az e-mail-címed, és küldünk egy biztonságos visszaállító hivatkozást.</p>
    @if(session('message'))<p class="retro-reservation-alert" role="status">{{ session('message') }}</p>@endif
    @if($errors->any())<p class="form-error" role="alert">{{ $errors->first() }}</p>@endif
    <form action="{{ route('password.email') }}" method="post">@csrf
        <label for="email">E-mail-cím</label>
        <input id="email" name="email" type="email" maxlength="255" required autocomplete="email" value="{{ old('email') }}">
        <button class="btn btn-cyber-primary" type="submit" style="margin-top:20px">Visszaállító hivatkozás küldése</button>
    </form>
    <p><a class="account-back" href="{{ route('login') }}">← Vissza a bejelentkezéshez</a></p>
</div></section>
@endsection
