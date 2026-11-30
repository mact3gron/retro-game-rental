@extends('layouts.app')
@section('title','Bejelentkezés – Retro Játék Kölcsönző')
@section('content')
<link rel="stylesheet" href="{{ asset('css/retro-password-18.css') }}?v=1801">
<script src="{{ asset('js/retro-password-18.js') }}?v=1801" defer></script>
<section class="account-shell"><div class="account-card">
    <span class="account-kicker">VISSZATÉRŐ JÁTÉKOS</span>
    <h1>Bejelentkezés</h1><p>Jelentkezz be a kölcsönzéshez és a saját kölcsönzéseid megtekintéséhez.</p>
    @if($errors->any())<div class="form-error" role="alert">{{ $errors->first() }}</div>@endif
    <form method="post" action="{{ route('login.submit') }}">@csrf
        <label for="email">E-mail-cím</label>
        <input id="email" name="email" type="email" autocomplete="username" value="{{ old('email') }}" required autofocus>
        <label for="password">Jelszó</label>
        <input id="password" name="password" type="password" autocomplete="current-password" required>
        <button type="submit" class="btn btn-cyber-primary account-submit">Belépés →</button>
    </form>
    <p class="account-help"><a href="{{ route('password.request') }}">Elfelejtetted a jelszavad?</a></p>
    <p class="account-help">Nincs még fiókod? <a href="{{ route('register') }}">Regisztráció</a></p>
</div></section>
@endsection
