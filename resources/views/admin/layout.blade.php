<!doctype html>
<html lang="hu"><head>
<meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="robots" content="noindex,nofollow">
<title>@yield('title','Retro Control')</title>
<link rel="icon" type="image/x-icon" href="{{ asset('favicon.ico') }}?v=2401">
<link rel="icon" type="image/svg+xml" href="{{ asset('retro-favicon.svg') }}?v=2401">
<script src="{{ asset('js/retro-tab.js') }}?v=2401" defer></script>
<style>
*{box-sizing:border-box}body{margin:0;background:linear-gradient(135deg,#06131b,#0d292b);color:#eafff3;font:15px system-ui,Arial}a{color:#54f3ab;text-decoration:none}a:hover{text-decoration:underline}.wrap{max-width:1180px;margin:auto;padding:20px}.adminbar{border-bottom:1px solid #315b53;background:#07191d}.bar-inner{display:flex;align-items:center;justify-content:space-between;gap:16px;flex-wrap:wrap}.brand{font-weight:850;letter-spacing:.07em;color:#58ffae;font-size:22px}.adminnav{display:flex;gap:18px;align-items:center;flex-wrap:wrap}h1{font-size:clamp(26px,4vw,38px);color:#58ffae;margin:18px 0}h2{font-size:19px}.panel{background:#0c2529;border:1px solid #2d645a;border-radius:14px;padding:22px;margin-top:18px;box-shadow:0 15px 45px #0002}.muted,small{color:#a9c7bd}label{display:block;font-size:13px;margin:13px 0 6px;color:#bdf4de}input,textarea,select{width:100%;padding:12px;border:1px solid #3c7367;background:#05191c;color:#f0fff8;border-radius:9px;font:inherit}textarea{min-height:98px}input:focus,textarea:focus{outline:2px solid #53f4aa}.formgrid{display:grid;grid-template-columns:1fr 1fr;gap:0 18px}.full{grid-column:1/-1}.button{display:inline-block;border:0;border-radius:9px;background:#4aeca2;color:#062418;padding:11px 16px;cursor:pointer;font:inherit;font-weight:800}.button:hover{filter:brightness(1.1);text-decoration:none}.button.secondary{background:transparent;color:#9ffad0;border:1px solid #397767}.button.danger{background:#dd8370;color:#20100d}.top-actions{display:flex;gap:10px;flex-wrap:wrap;align-items:center}.tablewrap{overflow:auto}table{border-collapse:collapse;width:100%;min-width:660px}th,td{text-align:left;border-bottom:1px solid #234e48;padding:13px 8px}th{color:#98ffc8;font-size:12px;letter-spacing:.08em}td small{display:block}.actions{display:flex;flex-wrap:wrap;gap:8px;align-items:center}.actions form{margin:0}.notice{border-radius:9px;padding:12px;background:#164b3d;border:1px solid #36a47b;margin:16px 0}.err{color:#ffbbb0;background:#3e1d26;border:1px solid #8e3945;border-radius:8px;padding:12px;margin:15px 0}.badge{display:inline-block;border-radius:9px;font-size:12px;padding:5px 9px;font-weight:750}.green{background:#135542;color:#64ffc1}.orange{background:#573822;color:#ffbd8c}.pager{margin:20px 0}.pager a{margin-right:15px}@media(max-width:650px){.formgrid{grid-template-columns:1fr}.wrap{padding:14px}}
   
/* Admin játéklapozó nyilainak javítása */
.pager nav svg {
    width: 20px !important;
    height: 20px !important;
    vertical-align: middle;
}
</style></head><body>
<header class="adminbar"><div class="wrap bar-inner"><a class="brand" href="{{ route('retro.admin.dashboard') }}">⌘ RETRO CONTROL</a>
<nav class="adminnav"><a href="{{ route('retro.admin.dashboard') }}">Vezérlőpult</a><a href="{{ route('retro.admin.games.index') }}">Játékok</a><a href="{{ route('retro.admin.loans.index') }}">Kölcsönzések</a><a href="{{ route('retro.admin.messages.index') }}">Üzenetek</a><a href="{{ route('retro.admin.users.index') }}">Felhasználók</a><a href="{{ route('home') }}">↗ Főoldal</a></nav></div></header>
<main class="wrap">
    @if(session('message'))<div class="notice" role="status">{{ session('message') }}</div>@endif
    @if($errors->any())<div class="err" role="alert">{{ $errors->first() }}</div>@endif
    @yield('content')
</main></body></html>
