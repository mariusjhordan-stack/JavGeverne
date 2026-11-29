// The page's dictionary, written by the server into <script id="i18n">. English text is the key.
let words = null;

export function t(text) {
  if (words === null) {
    try {
      words = JSON.parse(document.getElementById('i18n')?.textContent || '{}') || {};
    } catch {
      words = {};
    }
  }
  return words[text] ?? text;
}

export const language = () => document.body?.dataset.language || 'es';
export const currency = () => document.body?.dataset.currency || 'USD';
export const signedIn = () => document.body?.dataset.signedIn === 'true';
