@extends('layouts.app')
@section('title','Regisztráció – Retro Játék Kölcsönző')
@section('content')
<link rel="stylesheet" href="{{ asset('css/retro-password-18.css') }}?v=1801">
<script src="{{ asset('js/retro-password-18.js') }}?v=1801" defer></script>
<script>
// A widget eredményének kényelmes megjelenítése. Nem helyettesíti a szerveroldali ellenőrzést!
window.retroTurnstileSuccess = function (token) {
    var button = document.getElementById('retro-register-submit');
    var status = document.getElementById('retro-turnstile-status');
    if (button) button.disabled = !token;
    if (status) { status.textContent = 'Robotellenőrzés kész. Folytathatod a regisztrációt.'; status.dataset.error = 'false'; }
};
window.retroTurnstileExpired = function () {
    var button = document.getElementById('retro-register-submit');
    var status = document.getElementById('retro-turnstile-status');
    if (button) button.disabled = true;
    if (status) { status.textContent = 'Lejárt az ellenőrzés. Végezd el ismét.'; status.dataset.error = 'true'; }
};
window.retroTurnstileError = function () {
    var button = document.getElementById('retro-register-submit');
    var status = document.getElementById('retro-turnstile-status');
    if (button) button.disabled = true;
    if (status) { status.textContent = 'A robotellenőrzés nem töltődött be. Frissítsd az oldalt.'; status.dataset.error = 'true'; }
};
</script>
@if(config('retro_turnstile.site_key'))
<script src="https://challenges.cloudflare.com/turnstile/v0/api.js" async defer></script>
@endif
<section class="account-shell"><div class="account-card">
    <span class="account-kicker">ÚJ JÁTÉKOS</span>
    <h1>Regisztráció</h1><p>Hozz létre fiókot, hogy a katalógusban játékokat kölcsönözhess.</p>
    @if($errors->any())<div class="form-error" role="alert">{{ $errors->first() }}</div>@endif
    <form method="post" action="{{ route('register.submit') }}">@csrf
        <label for="name">Név</label>
        <input id="name" name="name" type="text" autocomplete="name" maxlength="120" value="{{ old('name') }}" required autofocus>
        <label for="email">E-mail-cím</label>
        <input id="email" name="email" type="email" autocomplete="email" maxlength="255" value="{{ old('email') }}" required>
        <label for="password">Jelszó (minimum 10 karakter)</label>
        <input id="password" name="password" type="password" autocomplete="new-password" minlength="10" required>
        <label for="password_confirmation">Jelszó újra</label>
        <input id="password_confirmation" name="password_confirmation" type="password" autocomplete="new-password" minlength="10" required>
        <p class="account-help">A vizsgaprojekt a fiók létrehozásának idejét, az utolsó bejelentkezést, a belépési IP-címet és az utolsó bejelentkezett aktivitást tárolja. Ezeket az adminisztrátor láthatja. A felületet próbaadatokkal használd.</p>
        <div class="retro-turnstile-field" aria-label="Robotellenőrzés">
            <p class="account-help"><strong>Robotellenőrzés:</strong> a regisztráció előtt ellenőrizzük, hogy nem automatikus program tölti ki az űrlapot.</p>
            @if(config('retro_turnstile.site_key'))
                <div class="cf-turnstile" data-sitekey="{{ config('retro_turnstile.site_key') }}" data-theme="dark" data-action="register" data-callback="retroTurnstileSuccess" data-expired-callback="retroTurnstileExpired" data-error-callback="retroTurnstileError"></div>
            @else
                <div class="form-error" role="alert">A robotellenőrzés nincs beállítva. A regisztráció átmenetileg nem érhető el.</div>
            @endif
            <p class="retro-turnstile-status" id="retro-turnstile-status" role="status" aria-live="polite"></p>
            @error('cf-turnstile-response')<div class="form-error" role="alert">{{ $message }}</div>@enderror
        </div>
        <button id="retro-register-submit" type="submit" class="btn btn-cyber-primary account-submit" disabled>Regisztráció →</button>
    </form>
    <p class="account-help">Van már fiókod? <a href="{{ route('login') }}">Jelentkezz be!</a></p>
</div></section>
@endsection

<style>
.retro-turnstile-field { margin: 1.15rem 0; padding: .75rem 0; }
.retro-turnstile-field .cf-turnstile { margin: .75rem 0; }
.retro-turnstile-field .account-help { line-height: 1.6; }
</style>
