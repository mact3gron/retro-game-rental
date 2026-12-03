// Retro Játék Kölcsönző – a böngészőfül címének körbefutó szövege.
(() => {
    'use strict';
    const originalTitle = document.title.trim() || 'Retro Játék Kölcsönző';
    const text = `🎮 ${originalTitle} ✦ Játékok, amikre mindig emlékezni fogunk! ✦ `;
    const symbols = Array.from(text);
    let position = 0;
    let intervalId = null;

    function updateTabTitle() {
        document.title = symbols.slice(position).join('') + symbols.slice(0, position).join('');
        position = (position + 1) % symbols.length;
    }

    function start() {
        if (intervalId !== null) return;
        updateTabTitle();
        intervalId = window.setInterval(updateTabTitle, 300);
    }

    function stop() {
        if (intervalId !== null) window.clearInterval(intervalId);
        intervalId = null;
        document.title = originalTitle;
    }

    document.addEventListener('visibilitychange', () => {
        if (document.hidden) stop(); else start();
    });
    if (!document.hidden) start();
})();
