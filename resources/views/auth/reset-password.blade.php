@extends('layouts.app')
@section('title', 'Új jelszó – Retro Játék Kölcsönző')
@section('content')
<section class="account-shell"><div class="account-card">
    <span class="account-kicker">FIÓK HELYREÁLLÍTÁSA</span>
    <h1>Új jelszó beállítása</h1>
    @if($errors->any())<p class="form-error" role="alert">{{ $errors->first() }}</p>@endif
    <form action="{{ route('password.update') }}" method="post">@csrf
        <input type="hidden" name="token" value="{{ $token }}">
        <label for="email">E-mail-cím</label>
        <input id="email" name="email" type="email" required maxlength="255" autocomplete="email" value="{{ old('email', $email) }}">
        <label for="password">Új jelszó (legalább 10 karakter)</label>
        <input id="password" name="password" type="password" required minlength="10" autocomplete="new-password">
        <label for="password_confirmation">Új jelszó még egyszer</label>
        <input id="password_confirmation" name="password_confirmation" type="password" required minlength="10" autocomplete="new-password">
        <button class="btn btn-cyber-primary" type="submit" style="margin-top:20px">Jelszó megváltoztatása</button>
    </form>
    <p><a class="account-back" href="{{ route('login') }}">← Vissza a bejelentkezéshez</a></p>
</div></section>
@endsection
