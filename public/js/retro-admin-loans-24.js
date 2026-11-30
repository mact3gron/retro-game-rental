/* Retro Jatek Kolcsonzo - 24. lepes: admin kolcsonzeslista automatikus AJAX frissitese. */
(() => {
  'use strict';
  const tableBody = document.getElementById('retro24-live-rows');
  const pager = document.getElementById('retro24-live-pager');
  const status = document.getElementById('retro24-live-status');
  const changed = document.getElementById('retro24-live-change');
  if (!tableBody || !pager || !status) return;

  let inFlight = false;
  let leaving = false;
  const intervalMs = 4000;
  const clock = new Intl.DateTimeFormat('hu-HU', {
    timeZone: 'Europe/Budapest', hour: '2-digit', minute: '2-digit', second: '2-digit'
  });

  async function refreshLoans() {
    if (inFlight || leaving || document.hidden) return;
    // Amig egy admin a visszahozas gombon dolgozik, ne csereljuk ki alatta a sort.
    const active = document.activeElement;
    if (active && tableBody.contains(active)) return;

    inFlight = true;
    const controller = new AbortController();
    const timeout = setTimeout(() => controller.abort(), 12000);
    try {
      const response = await fetch(window.location.href, {
        method: 'GET',
        headers: { 'Accept': 'text/html' },
        cache: 'no-store',
        credentials: 'same-origin',
        signal: controller.signal
      });
      if (!response.ok) throw new Error('HTTP ' + response.status);
      const html = await response.text();
      const doc = new DOMParser().parseFromString(html, 'text/html');
      const nextBody = doc.getElementById('retro24-live-rows');
      const nextPager = doc.getElementById('retro24-live-pager');
      // Belepeshez iranyitas vagy eltérő tartalom eseten NEM erintjuk a listat.
      if (!nextBody || !nextPager) throw new Error('A lista nem érhető el. Lehet, hogy lejárt a belépés.');
      if (leaving) return;

      // Csak valtozas eseten irjuk at a DOM-ot, igy a tabla nem villog.
      const changedRows = nextBody.innerHTML !== tableBody.innerHTML;
      if (changedRows) {
        // A visszahozast epp megnyomo admin gombjat ne valtsuk le.
        if (document.activeElement && tableBody.contains(document.activeElement)) return;
        tableBody.innerHTML = nextBody.innerHTML;
        changed?.classList.add('retro24-highlight');
        if (changed) changed.textContent = 'Új kölcsönzési adat érkezett';
      }
      if (nextPager.innerHTML !== pager.innerHTML) pager.innerHTML = nextPager.innerHTML;
      status.textContent = 'Élő kapcsolat • ellenőrizve: ' + clock.format(new Date());
      status.classList.remove('retro24-error');
    } catch (error) {
      if (leaving) return;
      status.textContent = 'Nem sikerült frissíteni • újrapróbálkozás 4 mp múlva';
      status.classList.add('retro24-error');
      // A korabban megjelenitett kolcsonzeseket NEM toroljuk.
    } finally {
      clearTimeout(timeout);
      inFlight = false;
    }
  }

  document.addEventListener('submit', () => { leaving = true; }, true);
  window.addEventListener('pagehide', () => { leaving = true; });
  document.addEventListener('visibilitychange', () => {
    if (!document.hidden) refreshLoans();
  });
  window.setInterval(refreshLoans, intervalMs);
})();
