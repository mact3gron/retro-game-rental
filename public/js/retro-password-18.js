/* Retro 18 – a jelszavak soha nem hagyják el a böngészőt az erősségmérés miatt. */
(function () {
  'use strict';

  const eye = '<svg viewBox="0 0 24 24" width="21" height="21" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M2 12s3.5-6 10-6 10 6 10 6-3.5 6-10 6S2 12 2 12Z"/><circle cx="12" cy="12" r="3"/></svg>';
  const eyeOff = '<svg viewBox="0 0 24 24" width="21" height="21" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M3 3 21 21"/><path d="M10.6 5.1A12.5 12.5 0 0 1 12 5c6.5 0 10 7 10 7a15.9 15.9 0 0 1-3.3 4"/><path d="M6.5 6.5C3.6 8.3 2 12 2 12s3.5 7 10 7c1.7 0 3.1-.5 4.3-1.2"/><path d="M10 10a3 3 0 0 0 4 4"/></svg>';

  function addEye(input) {
    const wrapper = document.createElement('div');
    wrapper.className = 'retro-password-wrap';
    input.parentNode.insertBefore(wrapper, input);
    wrapper.appendChild(input);

    const button = document.createElement('button');
    button.type = 'button';
    button.className = 'retro-password-eye';
    button.setAttribute('aria-label', 'Jelszó megjelenítése');
    button.setAttribute('aria-pressed', 'false');
    button.setAttribute('title', 'Jelszó megjelenítése');
    button.innerHTML = eye;
    button.addEventListener('click', function () {
      const visible = input.type === 'password';
      input.type = visible ? 'text' : 'password';
      button.setAttribute('aria-label', visible ? 'Jelszó elrejtése' : 'Jelszó megjelenítése');
      button.setAttribute('title', visible ? 'Jelszó elrejtése' : 'Jelszó megjelenítése');
      button.setAttribute('aria-pressed', String(visible));
      button.innerHTML = visible ? eyeOff : eye;
      input.focus({ preventScroll: true });
    });
    wrapper.appendChild(button);
  }

  function strength(password) {
    if (!password) return { step: 0, label: 'Még nincs megadva jelszó' };
    const types = [/[a-z]/.test(password), /[A-Z]/.test(password), /\d/.test(password), /[^A-Za-z0-9]/.test(password)].filter(Boolean).length;
    let score = 0;
    if (password.length >= 10) score++;
    if (password.length >= 14) score++;
    if (types >= 3) score++;
    if (password.length >= 18 && types >= 3) score++;
    if (password.length >= 22 && types >= 4) score++;
    const step = Math.min(4, score);
    return { step: step, label: step <= 1 ? 'Gyenge' : step === 2 ? 'Közepes' : step === 3 ? 'Erős' : 'Nagyon erős' };
  }

  function addStrength(input) {
    const region = document.createElement('div');
    region.className = 'retro-password-strength';
    region.innerHTML = '<div class="retro-strength-head"><span>Jelszó erőssége</span><strong class="retro-strength-text"></strong></div><div class="retro-strength-track" role="meter" aria-label="Jelszó erőssége" aria-valuemin="0" aria-valuemax="4" aria-valuenow="0"><span class="retro-strength-fill"></span></div><small>Legalább 10 karakter ajánlott; használj hosszú, egyedi jelszót. Ez csak tájékoztató jelzés.</small>';
    input.closest('.retro-password-wrap').insertAdjacentElement('afterend', region);
    const fill = region.querySelector('.retro-strength-fill');
    const text = region.querySelector('.retro-strength-text');
    const meter = region.querySelector('[role="meter"]');
    function update() {
      const result = strength(input.value);
      region.dataset.strength = String(result.step);
      fill.style.width = (result.step * 25) + '%';
      text.textContent = result.label;
      meter.setAttribute('aria-valuenow', String(result.step));
      meter.setAttribute('aria-valuetext', result.label);
    }
    input.addEventListener('input', update);
    update();
  }

  function addMatch(input, confirmation) {
    const result = document.createElement('p');
    result.className = 'retro-password-match';
    result.setAttribute('aria-live', 'polite');
    confirmation.closest('.retro-password-wrap').insertAdjacentElement('afterend', result);
    function update() {
      if (!confirmation.value) {
        result.textContent = 'Ismételd meg a jelszót.';
        result.dataset.matches = 'none';
      } else if (input.value === confirmation.value) {
        result.textContent = '✓ A két jelszó megegyezik.';
        result.dataset.matches = 'yes';
      } else {
        result.textContent = 'A két jelszó még nem egyezik.';
        result.dataset.matches = 'no';
      }
    }
    input.addEventListener('input', update);
    confirmation.addEventListener('input', update);
    update();
  }

  function start() {
    document.querySelectorAll('.account-shell input[type="password"]').forEach(addEye);
    const registerPassword = document.getElementById('password');
    const registerConfirm = document.getElementById('password_confirmation');
    const profilePassword = document.getElementById('new-password');
    const profileConfirm = document.getElementById('confirm-password');
    if (registerPassword && registerConfirm) {
      addStrength(registerPassword);
      addMatch(registerPassword, registerConfirm);
    }
    if (profilePassword && profileConfirm) {
      addStrength(profilePassword);
      addMatch(profilePassword, profileConfirm);
    }
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', start);
  } else {
    start();
  }
})();
