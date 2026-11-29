// "Continue with Google": the Firebase pop-up runs in the page; its ID token goes to /login/google, where the
// server checks it with auth-service and opens the session. No token is kept in the browser.
import { initializeApp } from 'firebase/app';
import { getAuth, GoogleAuthProvider, signInWithPopup, signOut } from 'firebase/auth';
import { t, language } from './lib/i18n.js';
import { api } from './lib/api.js';

// Public identifiers of the Firebase web app: they name the project, they do not grant access to it.
const projectId = 'cronos-geneve-relojes';
const onHosting = [`${projectId}.web.app`, `${projectId}.firebaseapp.com`].includes(window.location.hostname);
const app = initializeApp({
  projectId,
  apiKey: 'AIzaSyB6hPx4UZdAG5aDglLTBFqRkTx-bJgPZRs',
  appId: '1:11793541097:web:27cd41824bb49ae28d8d78',
  // Same host as the page when possible: mobile browsers block third-party storage.
  authDomain: onHosting ? window.location.hostname : `${projectId}.firebaseapp.com`,
});
const auth = getAuth(app);

const MESSAGES = {
  'auth/popup-blocked': 'Your browser blocked the Google window. Allow pop-ups and try again.',
  // Firebase only allows the addresses listed in its console (Authentication → Settings → Authorized domains).
  'auth/unauthorized-domain': 'Google sign-in is not enabled for {host} yet. Sign in with your e-mail and password.',
  'auth/network-request-failed': 'We could not reach the server. Check your connection and try again.',
};
const CANCELLED = ['auth/popup-closed-by-user', 'auth/cancelled-popup-request', 'auth/user-cancelled'];

/** Only paths on this site are followed after signing in. */
const safe = (from) => (from && from.startsWith('/') && !from.startsWith('//') ? from : '/');

function errorBox(button) {
  const scope = button.closest('main') || document;
  let box = scope.querySelector('[data-google-error]') || scope.querySelector('[data-form-error]');
  if (!box) {
    box = document.createElement('div');
    box.className = 'bg-red-50 border border-red-200 text-red-700 text-sm px-4 py-3 mb-6';
    box.setAttribute('role', 'alert');
    box.dataset.googleError = '';
    button.before(box);
  }
  return box;
}

document.querySelectorAll('[data-google-signin]').forEach((button) => {
  const busyIcon = button.querySelector('[data-busy]');
  const idleIcon = button.querySelector('[data-idle]');
  const setBusy = (busy) => {
    button.disabled = busy;
    if (busyIcon) busyIcon.hidden = !busy;
    if (idleIcon) idleIcon.style.display = busy ? 'none' : '';
  };

  button.addEventListener('click', async () => {
    const box = errorBox(button);
    if (box.hasAttribute('data-google-error')) box.hidden = true;
    setBusy(true);
    let user = null;
    try {
      auth.languageCode = language();
      const provider = new GoogleAuthProvider();
      provider.setCustomParameters({ prompt: 'select_account' });
      ({ user } = await signInWithPopup(auth, provider));
      await api('/login/google', { method: 'POST', body: { idToken: await user.getIdToken() } });
      // The Firebase session is not needed any more: ours lives on the server.
      signOut(auth).catch(() => {});
      window.location.assign(safe(button.dataset.from));
    } catch (err) {
      setBusy(false);
      if (user) signOut(auth).catch(() => {});
      if (CANCELLED.includes(err?.code)) return;
      const fromServer = err?.status ? err.body?.error : null;
      box.textContent = fromServer || t(MESSAGES[err?.code] ?? 'Google sign-in failed. Please try again.').replace('{host}', window.location.hostname);
      box.hidden = false;
    }
  });
});
