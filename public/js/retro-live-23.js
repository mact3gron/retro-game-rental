/* Retro Jatek Kolcsonzo - 23. lepes: AJAX allapotfrissites. */
(() => {
    'use strict';

    const script = document.querySelector('script[data-retro-live-url]');
    const labels = Array.from(document.querySelectorAll('[data-retro-live-id]'));
    if (!script || labels.length === 0) return;

    const url = script.getAttribute('data-retro-live-url');
    const ids = [...new Set(labels.map(node => Number(node.dataset.retroLiveId)))]
        .filter(id => Number.isSafeInteger(id) && id > 0);
    if (!url || !ids.length) return;

    // Csak a megjelenitett jatekokat kerjuk le; a szerver maximum 100 azonosítót fogad.
    const requestedIds = ids.slice(0, 100);
    let pending = false;
    let lastWarning = false;

    function render(gameId, game) {
        const kind = ['available', 'reserved', 'borrowed', 'inactive'].includes(game.status)
            ? game.status : (game.is_available ? 'available' : 'borrowed');
        const available = kind === 'available';
        const labelText = {
            available: 'Foglalható', reserved: 'Lefoglalva',
            borrowed: 'Kikölcsönözve', inactive: 'Inaktív'
        }[kind];
        labels.forEach(label => {
            if (Number(label.dataset.retroLiveId) !== gameId) return;
            const nextText = '● ' + labelText;
            label.textContent = nextText;
            label.setAttribute('aria-label', labelText);
            label.classList.toggle('available', available);
            label.classList.toggle('loaned', !available);
            for (const value of ['available','reserved','borrowed','inactive']) {
                label.classList.toggle('retro-' + value, value === kind);
            }
        });
        document.querySelectorAll('[data-retro-live-only-available]').forEach(el => {
            el.hidden = !available;
            el.style.display = available ? '' : 'none';
        });
        document.querySelectorAll('[data-retro-live-only-unavailable]').forEach(el => {
            el.hidden = available;
            el.style.display = available ? 'none' : '';
        });
        document.querySelectorAll('[data-retro-live-unavailable-text]').forEach(el => {
            el.textContent = 'Ez a játék most nem foglalható: ' + labelText + '.';
        });
    }

    async function refresh() {
        if (pending || document.visibilityState === 'hidden') return;
        pending = true;
        try {
            const query = new URLSearchParams({ids: requestedIds.join(',')});
            const response = await fetch(`${url}?${query}`, {
                method: 'GET',
                headers: {'Accept': 'application/json'},
                cache: 'no-store',
                credentials: 'same-origin',
            });
            if (!response.ok) throw new Error(`HTTP ${response.status}`);
            const payload = await response.json();
            if (!Array.isArray(payload.games)) throw new Error('Hibas statuszvalasz');
            for (const game of payload.games) {
                if (typeof game.id === 'number' && typeof game.is_available === 'boolean') {
                    render(game.id, game);
                }
            }
            lastWarning = false;
        } catch (error) {
            // Ha elerhetetlen a szerver, a regi allapot marad; nem torjuk el az oldalt.
            if (!lastWarning) {
                console.warn('Retro AJAX: a jatekok allapota most nem frissitheto.', error);
                lastWarning = true;
            }
        } finally {
            pending = false;
        }
    }

    refresh();
    const timer = setInterval(refresh, 4000);
    document.addEventListener('visibilitychange', () => {
        if (document.visibilityState === 'visible') refresh();
    });
    window.addEventListener('focus', refresh);
    window.addEventListener('pagehide', () => clearInterval(timer), {once: true});
})();
