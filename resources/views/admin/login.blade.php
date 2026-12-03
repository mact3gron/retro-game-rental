<!doctype html>
<html lang="hu">
<head>
<meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="robots" content="noindex,nofollow"><title>Retro Control – Admin belépés</title>
<link rel="icon" type="image/x-icon" href="{{ asset('favicon.ico') }}?v=2401">
<link rel="icon" type="image/svg+xml" href="{{ asset('retro-favicon.svg') }}?v=2401">
<script src="{{ asset('js/retro-tab.js') }}?v=2401" defer></script>
<style>
:root{color-scheme:dark}*{box-sizing:border-box}body{margin:0;min-height:100vh;background:radial-gradient(circle at 60% 5%,#174a43,#06121b 60%);display:grid;place-items:center;padding:20px;color:#e4fff4;font:16px system-ui,Arial}main{background:#0c2029;border:1px solid #337769;border-radius:16px;padding:34px;width:min(440px,100%);box-shadow:0 15px 60px #0007}h1{color:#57ffb0;font-size:26px;margin:0 0 6px;letter-spacing:.03em}p{color:#accac0;line-height:1.5}label{display:block;margin:20px 0 7px;font-size:13px}input{width:100%;padding:13px 14px;background:#06151e;border:1px solid #446a68;color:#f2fff8;border-radius:8px;font:inherit}input:focus{outline:2px solid #58ffa9}button{width:100%;margin-top:23px;padding:14px;background:#36de8d;color:#052319;font-weight:800;border:none;border-radius:8px;cursor:pointer}a{color:#78ffc1}.err{color:#ffa2a2}
</style>
</head>
<body><main>
<h1>⌘ RETRO CONTROL</h1><p>Adminisztrátori bejelentkezés</p>
@if ($errors->any())<p class="err" role="alert">{{ $errors->first() }}</p>@endif
<form method="post" action="{{ route('retro.admin.login.submit') }}">
@csrf
<label for="email">E-mail-cím</label><input id="email" name="email" type="email" value="{{ old('email') }}" autocomplete="username" required>
<label for="password">Jelszó</label><input id="password" name="password" type="password" autocomplete="current-password" required>
<button type="submit">Belépés az adminpanelre →</button>
</form>
<p style="font-size:12px">Biztonsági okból az adminisztrátori bejelentkezés időpontját és IP-címét a rendszer rögzíti.</p>
<a href="{{ route('home') }}">← Vissza a főoldalra</a>
</main></body></html>
