// The watch advisor: a small chat in the corner that asks the AI service for suggestions from the catalogue.
// The conversation survives moving between pages (sessionStorage), and ends when the panel is closed or the
// visitor signs in or out, as in the React app.
import { t, language, currency, signedIn } from './lib/i18n.js';
import { api } from './lib/api.js';
import { display, money } from './lib/format.js';

const MAX_HISTORY = 15;
const STORE = 'cronos-advisor';
const ICON_ARROW = '<svg xmlns="http://www.w3.org/2000/svg" width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M7 7h10v10"/><path d="M7 17 17 7"/></svg>';
const ICON_SCAN = '<svg xmlns="http://www.w3.org/2000/svg" width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M3 7V5a2 2 0 0 1 2-2h2"/><path d="M17 3h2a2 2 0 0 1 2 2v2"/><path d="M21 17v2a2 2 0 0 1-2 2h-2"/><path d="M7 21H5a2 2 0 0 1-2-2v-2"/><path d="M7 12h10"/></svg>';

const $ = (selector, root = document) => root.querySelector(selector);

function start() {
  const launcher = $('[data-advisor-launcher]');
  const panel = $('[data-advisor-panel]');
  if (!launcher || !panel) return;
  display.language = language();
  display.currency = currency();

  const log = $('[data-advisor-log]', panel);
  const welcome = $('[data-advisor-welcome]', panel);
  const list = $('[data-advisor-messages]', panel);
  const busyNote = $('[data-advisor-busy]', panel);
  const errorBox = $('[data-advisor-error]', panel);
  const errorText = $('[data-advisor-error-text]', panel);
  const resetButton = $('[data-advisor-reset]', panel);
  const form = $('[data-advisor-form]', panel);
  const input = $('[data-advisor-input]', panel);
  const sendButton = $('[data-advisor-send]', panel);

  const who = signedIn() ? 'in' : 'out';
  let messages = [];
  let busy = false;
  let error = null;
  let conversation = 0;
  let open = false;

  try {
    const saved = JSON.parse(sessionStorage.getItem(STORE) || 'null');
    // Signing in or out starts a clean conversation, so the next person never reads the last one's.
    if (saved && saved.who === who && Array.isArray(saved.messages)) {
      messages = saved.messages;
      open = saved.open === true;
    }
  } catch { /* nothing remembered */ }

  const remember = () => {
    try { sessionStorage.setItem(STORE, JSON.stringify({ who, messages, open })); } catch { /* ignore */ }
  };

  const productCard = (p) => {
    const href = `/product/${encodeURIComponent(p.id)}`;
    const li = document.createElement('li');
    li.className = 'group flex bg-white/70 ring-1 ring-gold-dark/20 hover:ring-gold-dark/60 transition-shadow';
    const image = document.createElement('a');
    image.href = href;
    image.tabIndex = -1;
    image.setAttribute('aria-hidden', 'true');
    image.className = 'w-24 shrink-0 spotlight overflow-hidden';
    if (p.imageUrl) {
      const img = document.createElement('img');
      img.src = p.imageUrl;
      img.alt = '';
      img.className = 'w-full h-full min-h-28 object-cover mix-blend-multiply transition-transform duration-700 group-hover:scale-105';
      image.append(img);
    }
    const body = document.createElement('div');
    body.className = 'flex-1 min-w-0 px-4 py-3 flex flex-col';
    const name = document.createElement('p');
    name.className = 'font-serif text-lg leading-tight text-ink';
    name.textContent = p.name;
    const price = document.createElement('p');
    price.className = 'font-serif text-gold-dark text-lg leading-none mt-1 tabular';
    price.textContent = money(p.price, p.currency);
    const links = document.createElement('div');
    links.className = 'mt-auto pt-3 flex flex-wrap gap-x-5 gap-y-1 text-[0.6rem] font-medium tracking-[0.2em] uppercase text-ink';
    const linkClass = 'inline-flex items-center gap-1 py-1 border-b border-ink/30 hover:text-gold-dark hover:border-gold-dark';
    const see = document.createElement('a');
    see.href = href;
    see.className = linkClass;
    see.textContent = `${t('See watch')} `;
    see.insertAdjacentHTML('beforeend', ICON_ARROW);
    const tryOn = document.createElement('a');
    tryOn.href = `${href}?tryon=1`;
    tryOn.className = linkClass;
    tryOn.insertAdjacentHTML('afterbegin', ICON_SCAN);
    tryOn.append(` ${t('Try on')}`);
    links.append(see, tryOn);
    body.append(name, price, links);
    li.append(image, body);
    // Following a suggestion closes the panel; the conversation is kept for when it is opened again.
    li.querySelectorAll('a').forEach((a) => a.addEventListener('click', () => { open = false; remember(); }));
    return li;
  };

  const render = () => {
    welcome.hidden = messages.length > 0;
    resetButton.hidden = messages.length === 0;
    list.replaceChildren(...messages.map((m) => {
      if (m.role === 'user') {
        const p = document.createElement('p');
        p.className = 'advisor-you ml-auto w-fit max-w-[85%] bg-ink text-[#f7f3ec] px-4 py-2.5 whitespace-pre-wrap break-words';
        p.textContent = m.text;
        return p;
      }
      const box = document.createElement('div');
      box.className = 'border-l border-gold-dark/45 pl-4';
      const who = document.createElement('p');
      who.className = 'text-[0.56rem] tracking-[0.32em] uppercase text-gold-dark mb-1.5';
      who.textContent = 'Cronos';
      const text = document.createElement('p');
      text.className = 'text-ink/90 whitespace-pre-wrap break-words';
      text.textContent = m.text;
      box.append(who, text);
      if (m.products?.length) {
        const ul = document.createElement('ul');
        ul.className = 'mt-4 space-y-3';
        ul.append(...m.products.map(productCard));
        box.append(ul);
      }
      if (m.basic) {
        const note = document.createElement('p');
        note.className = 'text-xs text-charcoal/60 mt-2 italic';
        note.textContent = t('Basic mode: answered from the catalogue, without AI');
        box.append(note);
      }
      return box;
    }));
    busyNote.hidden = !busy;
    errorBox.hidden = !error;
    errorText.textContent = error ? t(error) : '';
    sendButton.disabled = busy || !input.value.trim();
    if (open) requestAnimationFrame(() => { log.scrollTop = log.scrollHeight; });
  };

  const setOpen = (value) => {
    open = value;
    panel.hidden = !open;
    launcher.setAttribute('aria-expanded', String(open));
    launcher.querySelectorAll('[data-when-open]').forEach((el) => { el.hidden = !open; });
    launcher.querySelectorAll('[data-when-closed]').forEach((el) => { el.hidden = open; });
    // On phones the panel covers the screen, so the launcher steps aside.
    launcher.classList.toggle('hidden', open);
    launcher.classList.toggle('sm:inline-flex', open);
    launcher.classList.toggle('inline-flex', !open);
    remember();
    if (open) { render(); input.focus(); }
  };

  const reset = () => {
    conversation += 1;
    messages = [];
    error = null;
    busy = false;
    input.value = '';
    remember();
    render();
  };

  const close = () => { reset(); setOpen(false); launcher.focus(); };

  const request = async (history) => {
    const id = conversation;
    busy = true;
    error = null;
    render();
    try {
      const recent = history.slice(-MAX_HISTORY);
      // The model expects a conversation to begin with the customer.
      while (recent.length && recent[0].role !== 'user') recent.shift();
      const answer = await api('/api/advisor/chat', {
        method: 'POST',
        body: { messages: recent.map(({ role, text }) => ({ role, text: text.slice(0, 1500) })), language: language(), currency: currency() },
        timeout: 25000,
      });
      if (id === conversation) messages = [...history, { role: 'model', text: answer.reply, products: answer.products, basic: answer.basic }];
    } catch (err) {
      if (id === conversation) {
        error = err?.status === 429
          ? 'You are writing very fast. Wait a minute and try again.'
          : 'The advisor is not available right now. You can keep browsing the collection.';
      }
    } finally {
      if (id === conversation) { busy = false; remember(); render(); }
    }
  };

  const send = (text) => {
    const clean = text.trim();
    if (!clean || busy) return;
    // After a failure the unanswered message is replaced, so the roles keep alternating.
    const base = messages.at(-1)?.role === 'user' ? messages.slice(0, -1) : messages;
    messages = [...base, { role: 'user', text: clean }];
    input.value = '';
    remember();
    request(messages);
  };

  launcher.addEventListener('click', () => (open ? close() : setOpen(true)));
  $('[data-advisor-close]', panel).addEventListener('click', close);
  resetButton.addEventListener('click', reset);
  panel.addEventListener('keydown', (e) => { if (e.key === 'Escape') close(); });
  panel.querySelectorAll('[data-advisor-starter]').forEach((b) => b.addEventListener('click', () => send(b.dataset.advisorStarter)));
  $('[data-advisor-retry]', panel).addEventListener('click', () => request(messages));
  input.addEventListener('input', () => { sendButton.disabled = busy || !input.value.trim(); });
  form.addEventListener('submit', (e) => { e.preventDefault(); send(input.value); });

  render();
  if (open) setOpen(true);
}

if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start);
else start();
