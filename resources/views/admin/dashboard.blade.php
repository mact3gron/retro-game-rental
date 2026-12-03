<!doctype html>
<html lang="hu">
<head>
<meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="robots" content="noindex,nofollow"><title>Retro Control – Adminpanel</title>
<link rel="icon" type="image/x-icon" href="{{ asset('favicon.ico') }}?v=2401">
<link rel="icon" type="image/svg+xml" href="{{ asset('retro-favicon.svg') }}?v=2401">
<script src="{{ asset('js/retro-tab.js') }}?v=2401" defer></script>
<style>
:root{color-scheme:dark}*{box-sizing:border-box}body{margin:0;color:#edfff5;background:linear-gradient(145deg,#07131d,#102c30 65%,#06141b);font:15px system-ui,Arial}header,main{max-width:1100px;margin:auto;padding:24px}header{display:flex;align-items:center;justify-content:space-between;gap:20px;border-bottom:1px solid #355f59}h1{font-size:clamp(25px,4vw,40px);color:#58ffac;letter-spacing:.06em;margin:8px 0}h2{color:#cfffe9;font-size:19px}p{line-height:1.6;color:#b4d6cd}form{margin:0}button{background:#55e69e;color:#06261a;border:0;border-radius:8px;font-weight:800;padding:12px 18px;cursor:pointer}button:hover{filter:brightness(1.12)}.btn-red{background:#e78a76}.logout{background:transparent;border:1px solid #587b70;color:#d4f3e7}.grid{display:grid;grid-template-columns:1fr 1fr;gap:20px}.panel{background:#0d252b;border:1px solid #366a5d;border-radius:16px;padding:24px;box-shadow:0 12px 35px #0003}.small{color:#9dc6b8;font-size:12px}.value{font-size:clamp(26px,5vw,52px);font-weight:800;color:#58ffac}.status{font-weight:bold;color:#56f9b2}.status.off{color:#ffb67b}.button-row{display:flex;gap:12px;flex-wrap:wrap;margin-top:18px}.notice{background:#153e37;color:#b8ffda;border:1px solid #4cbf84;border-radius:8px;padding:12px}.muted{font-size:13px}.brand{color:#56ffb0;text-decoration:none}.clock{font-variant-numeric:tabular-nums;letter-spacing:.05em}.log{border-top:1px solid #2e514c;margin-top:15px;padding-top:15px}.tag{font-size:11px;color:#8fffc5;letter-spacing:.12em}@media(max-width:700px){.grid{grid-template-columns:1fr}header{flex-wrap:wrap}header,main{padding:16px}}

.retro-world-clock{display:flex;flex-direction:column;gap:8px}
.retro-world-clock select{width:100%;max-width:340px;margin-top:8px;padding:10px 14px;border:1px solid #3bac85;border-radius:10px;background:#092323;color:#e6fff4;font:600 15px system-ui,Arial;outline-offset:3px;cursor:pointer}
.retro-world-clock select:focus{outline:2px solid #57ffb5}
.retro-world-clock select option{background:#0d252b;color:#edfff5}
.retro-world-clock .clock{font-size:clamp(28px,4vw,48px);color:#58ffac}
.retro-world-clock .retro-tz-hint{font-size:12px;line-height:1.5;max-width:38ch;margin:5px 0 0;color:#a9cabe}
</style>
</head>
<body>
<header><div><span class="tag">ADMINISZTRÁTORI VEZÉRLŐPULT</span><h1>⌘ RETRO CONTROL</h1></div>
<div><a class="brand" href="{{ route('retro.admin.games.index') }}">🎮 Játékok kezelése</a>
<a class="brand" style="margin-left:14px" href="{{ route('retro.admin.reservations.index') }}">◈ Foglalások</a>
<a class="brand" style="margin-left:14px" href="{{ route('retro.admin.loans.index') }}">📋 Kölcsönzések</a>
<a class="brand" style="margin-left:14px" href="{{ route('retro.admin.messages.index') }}">✉ Üzenetek</a>
<a class="brand" style="margin-left:14px" href="{{ route('retro.admin.users.index') }}">👥 Felhasználók</a>
<a class="brand" style="margin-left:14px" href="{{ route('home') }}">↗ Főoldal</a>
<form method="post" action="{{ route('retro.admin.logout') }}" style="display:inline-block;margin-left:12px">@csrf<button class="logout" type="submit">Kijelentkezés</button></form></div></header>
<main>
<p class="small">A webes adminpanel a foglalások áttekintésére szolgál; a teljes kölcsönzői ügyintézést a Java Arcade alkalmazásból végezzük.</p>
@if (session('message'))<div class="notice" role="status">{{ session('message') }}</div>@endif
<div class="grid" style="margin-top:22px">
<section class="panel"><span class="tag">PUBLIKÁLÁS</span><h2>Nyilvános weboldal</h2>
<p class="status {{ $publicEnabled ? '' : 'off' }}">● {{ $publicEnabled ? 'BEKAPCSOLVA' : 'KIKAPCSOLVA' }}</p>
<p>Ha kikapcsolod, a látogatók csak egy tájékoztató oldalt látnak. Adminisztrátorként továbbra is ellenőrizheted a katalógust.</p>
<div class="button-row">
<form method="post" action="{{ route('retro.admin.visibility') }}">@csrf<button type="submit" name="public_enabled" value="1">Nyilvánossá teszem</button></form>
<form method="post" action="{{ route('retro.admin.visibility') }}">@csrf<button class="btn-red" type="submit" name="public_enabled" value="0">Oldal elrejtése</button></form>
</div>
</section>
<section class="panel"><span class="tag">RENDSZER</span><h2>Gyűjtemény</h2><div class="value">{{ number_format($totalGames, 0, ',', ' ') }}</div><p>játék az adatbázisban</p><div class="log retro-world-clock">
    <label class="tag" for="retro-timezone">VILÁGÓRA / IDŐZÓNA</label>
    <select id="retro-timezone" aria-label="Világóra időzónájának kiválasztása">
      <option value="Europe/Budapest">🇭🇺 Budapest</option>
      <option value="Europe/London">🇬🇧 London</option>
      <option value="Europe/Berlin">🇩🇪 Berlin</option>
      <option value="America/New_York">🇺🇸 New York</option>
      <option value="America/Los_Angeles">🇺🇸 Los Angeles</option>
      <option value="Asia/Tokyo">🇯🇵 Tokió</option>
      <option value="Australia/Sydney">🇦🇺 Sydney</option>
      <option value="UTC">🌐 UTC</option>
    </select>
    <div class="value clock" id="clock" aria-live="off">--:--:--</div>
    <div id="date" class="small"></div>
    <p class="small retro-tz-hint">A kiválasztott időzóna csak az óra kijelzését módosítja, nem a foglalások határidejét.</p>
  </div></section>
<section class="panel"><span class="tag">BIZTONSÁG</span><h2>Utolsó adminbejelentkezés</h2>
<p><strong>Fiók:</strong> {{ $admin->email }}</p>
<p><strong>Időpont:</strong> {{ $admin->last_login_at ? \Carbon\Carbon::parse($admin->last_login_at)->timezone('Europe/Budapest')->format('Y.m.d. H:i:s') : 'Még nincs adat' }}</p>
<p><strong>IP-cím:</strong> {{ $admin->last_login_ip ?: 'Nincs adat' }}</p>
<p class="muted">Ez a saját adminfiók belépési adata. A felhasználói utolsó aktivitás és a belépés ideje a Felhasználók menüpontban ellenőrizhető.</p>
</section>
<section class="panel"><span class="tag">TÁJÉKOZTATÁS</span><h2>Vizsgaprojekt</h2>
<p>Ez egy nem kereskedelmi célú, oktatási projekt. A kölcsönzések bemutató jellegűek, nem valódi szolgáltatások.</p>
<p class="muted">Az adminpanel kizárólag bejelentkezett adminisztrátor számára elérhető. A publikus kapcsoló a Laravel oldalakat és katalógusútvonalakat szabályozza.</p>
</section>
</div>
</main>
<script>
// Kizárólag kliensoldali világóra: az alkalmazás és az adatbázis időzónáját nem állítja át.
(function () {
  'use strict';
  const select = document.getElementById('retro-timezone');
  const clock = document.getElementById('clock');
  const date = document.getElementById('date');
  const storageKey = 'retro-control-display-timezone-v1';
  const allowed = Array.from(select.options, function (option) { return option.value; });
  try {
    const saved = window.localStorage.getItem(storageKey);
    if (saved && allowed.includes(saved)) select.value = saved;
  } catch (error) { /* A világóra tárolás nélkül is működik. */ }

  function showTime() {
    const now = new Date();
    const timeZone = select.value;
    try {
      clock.textContent = new Intl.DateTimeFormat('hu-HU', {
        timeZone: timeZone, hour: '2-digit', minute: '2-digit', second: '2-digit', hour12: false
      }).format(now);
      date.textContent = new Intl.DateTimeFormat('hu-HU', {
        timeZone: timeZone, year: 'numeric', month: 'long', day: 'numeric', weekday: 'long'
      }).format(now);
    } catch (error) {
      clock.textContent = 'Időzóna nem elérhető';
      date.textContent = '';
    }
  }
  select.addEventListener('change', function () {
    try { window.localStorage.setItem(storageKey, select.value); }
    catch (error) { /* Privát böngészésben is működik, csak nem ment. */ }
    showTime();
  });
  showTime();
  window.setInterval(showTime, 1000);
}());
</script>
</body></html>
