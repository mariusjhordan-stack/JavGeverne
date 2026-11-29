// Small notices in the corner, like the ones the server renders after a form (layout.html, .toaster).
import { t } from './i18n.js';

const ICONS = {
  success: '<svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="12" r="10"/><path d="m9 12 2 2 4-4"/></svg>',
  error: '<svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="12" r="10"/><path d="m15 9-6 6"/><path d="m9 9 6 6"/></svg>',
  info: '<svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="12" r="10"/><path d="M12 16v-4"/><path d="M12 8h.01"/></svg>',
};
const CLOSE = '<svg xmlns="http://www.w3.org/2000/svg" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M18 6 6 18"/><path d="m6 6 12 12"/></svg>';
const LIFETIME = 4500;

function dismiss(el) {
  if (!el.isConnected || el.classList.contains('is-leaving')) return;
  el.classList.add('is-leaving');
  setTimeout(() => el.remove(), 300);
}

/** Lets a notice close itself after a while, and on its button. */
export function arm(el) {
  el.querySelector('[data-toast-close]')?.addEventListener('click', () => dismiss(el));
  let timer = setTimeout(() => dismiss(el), LIFETIME);
  el.addEventListener('pointerenter', () => clearTimeout(timer));
  el.addEventListener('pointerleave', () => { timer = setTimeout(() => dismiss(el), LIFETIME / 2); });
}

/** Shows a notice. text is shown as given (translate it first). */
export function toast(text, type = 'success') {
  const box = document.querySelector('[data-toaster]');
  if (!box) return;
  const el = document.createElement('div');
  el.className = 'toast';
  el.dataset.type = type;
  el.setAttribute('role', type === 'error' ? 'alert' : 'status');
  el.innerHTML = `<span class="toast-icon">${ICONS[type] || ICONS.info}</span><span class="toast-text"></span>`
    + `<button type="button" class="toast-close" data-toast-close aria-label="${t('Close')}">${CLOSE}</button>`;
  el.querySelector('.toast-text').textContent = text;
  box.append(el);
  arm(el);
}
