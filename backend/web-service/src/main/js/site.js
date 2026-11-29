// Everything the server-rendered pages do in the browser: the navigation, the house's moving ornaments, the bag
// and comparison, the product gallery, and small conveniences on forms. Each part looks for its own markup and
// does nothing when the page has none, so one script serves every page.
import { t, signedIn } from './lib/i18n.js';
import { api, errorMessage } from './lib/api.js';
import { toast, arm } from './lib/toast.js';
import { cart, saveCart, cartCount, compare, saveCompare, MAX_COMPARE, rememberZone } from './lib/visitor.js';
import { genevaNow, clock } from './lib/geneva.js';

const $ = (selector, root = document) => root.querySelector(selector);
const $$ = (selector, root = document) => [...root.querySelectorAll(selector)];
const reduced = () => matchMedia('(prefers-reduced-motion: reduce)').matches;

/* ---------- Appearing on scroll ---------- */
function reveal() {
  const items = $$('.reveal');
  if (!items.length) return;
  document.documentElement.classList.add('js-motion');
  if (reduced() || !('IntersectionObserver' in window)) {
    items.forEach((el) => el.classList.add('is-visible'));
    return;
  }
  const observer = new IntersectionObserver((entries) => {
    entries.forEach((entry) => {
      if (entry.isIntersecting) { entry.target.classList.add('is-visible'); observer.unobserve(entry.target); }
    });
  }, { rootMargin: '0px 0px -8% 0px', threshold: 0.08 });
  items.forEach((el) => observer.observe(el));
}

/* ---------- Menus: language, account, sort ---------- */
function menus() {
  $$('[data-menu]').forEach((menu) => {
    const button = $('[data-menu-button]', menu);
    const panel = $('[data-menu-panel]', menu);
    if (!button || !panel) return;
    const set = (open) => {
      panel.hidden = !open;
      button.setAttribute('aria-expanded', String(open));
      $('[data-chevron]', button)?.classList.toggle('rotate-180', open);
      if (open) {
        // On phones the language panel spans the screen just under the button.
        panel.style.setProperty('--lang-top', `${Math.round(button.getBoundingClientRect().bottom + 12)}px`);
        $$('[data-menu]').forEach((other) => { if (other !== menu) other.dispatchEvent(new Event('menu:close')); });
      }
    };
    button.addEventListener('click', () => set(panel.hidden));
    menu.addEventListener('menu:close', () => set(false));
    document.addEventListener('pointerdown', (e) => { if (!panel.hidden && !menu.contains(e.target)) set(false); });
    document.addEventListener('keydown', (e) => {
      if (e.key === 'Escape' && !panel.hidden) { set(false); button.focus(); }
    });
  });
}

/* ---------- Navigation bar: thinner and solid once the page scrolls; the phone menu ---------- */
function navbar() {
  const header = $('[data-navbar]');
  if (!header) return;
  const overHero = header.dataset.overHero === 'true';
  const topbar = $('[data-topbar]', header);
  const plate = $('[data-navbar-plate]', header);
  const row = $('[data-navbar-row]', header);
  const wordmark = $('[data-wordmark-link]', header);
  const tones = $$('[data-tone]', header);
  const toggle = $('[data-mobile-toggle]', header);
  const mobile = $('#mobile-menu');
  const SOLID = ['bg-bone/92', 'backdrop-blur-md', 'border-b', 'hairline', 'shadow-[0_10px_30px_-24px_rgba(16,14,11,0.5)]'];
  let menuOpen = false;

  const paint = () => {
    const scrolled = window.scrollY > 40;
    const transparent = overHero && !scrolled && !menuOpen;
    topbar?.classList.toggle('h-0', scrolled);
    topbar?.classList.toggle('opacity-0', scrolled);
    topbar?.classList.toggle('h-8', !scrolled);
    topbar?.classList.toggle('opacity-100', !scrolled);
    row?.classList.toggle('h-16', scrolled);
    row?.classList.toggle('h-20', !scrolled);
    plate?.classList.toggle('bg-transparent', transparent);
    SOLID.forEach((c) => plate?.classList.toggle(c, !transparent));
    tones.forEach((el) => { el.classList.toggle('text-[#f7f3ec]', transparent); el.classList.toggle('text-ink', !transparent); });
    wordmark?.classList.toggle('text-[#f7f3ec]', transparent);
    wordmark?.classList.toggle('text-ink', !transparent);
  };
  paint();
  window.addEventListener('scroll', paint, { passive: true });

  toggle?.addEventListener('click', () => {
    menuOpen = !menuOpen;
    mobile.hidden = !menuOpen;
    toggle.setAttribute('aria-expanded', String(menuOpen));
    $('[data-when-open]', toggle).hidden = !menuOpen;
    $('[data-when-closed]', toggle).hidden = menuOpen;
    $$('[data-menu]').forEach((m) => m.dispatchEvent(new Event('menu:close')));
    paint();
  });
}

/* ---------- Power reserve: a gold hairline that winds up as the visitor reads down ---------- */
function powerReserve() {
  const bar = $('[data-power-reserve]');
  if (!bar) return;
  const update = () => {
    const room = document.documentElement.scrollHeight - window.innerHeight;
    bar.style.transform = `scaleX(${room > 0 ? Math.min(1, window.scrollY / room) : 0})`;
  };
  update();
  window.addEventListener('scroll', update, { passive: true });
  window.addEventListener('resize', update);
}

/* ---------- Geneva time: clocks in text, the small dials and the hero dial ---------- */
function genevaTime() {
  const texts = $$('[data-geneva-clock]');
  const minis = $$('[data-mini-dial]');
  const hero = $('[data-dial-hero]');
  if (!texts.length && !minis.length && !hero) return;

  const turn = (el, degrees) => el?.setAttribute('transform', `rotate(${degrees})`);
  const everySecond = () => {
    texts.forEach((el) => { el.textContent = clock(el.hasAttribute('data-seconds')); });
    const { h, m, s } = genevaNow();
    minis.forEach((svg) => {
      turn($('[data-hand="hour"]', svg), (h % 12) * 30 + m * 0.5);
      turn($('[data-hand="minute"]', svg), m * 6 + s * 0.1);
      turn($('[data-hand="second"]', svg), s * 6);
    });
  };
  everySecond();
  setInterval(everySecond, 1000);

  if (!hero) return;
  // The working dial: a sweeping seconds hand, eight beats a second like a mechanical movement.
  const still = reduced();
  const hands = { hour: $('[data-hand="hour"]', hero), minute: $('[data-hand="minute"]', hero), second: $('[data-hand="second"]', hero) };
  const tick = () => {
    const { h, m, s, ms } = genevaNow();
    const beat = still ? 0 : Math.floor(ms / 125) / 8;
    turn(hands.second, ((s + beat) / 60) * 360);
    turn(hands.minute, ((m + s / 60) / 60) * 360);
    turn(hands.hour, (((h % 12) + m / 60) / 12) * 360);
  };
  tick();
  if (still) setInterval(tick, 1000);
  else { const loop = () => { tick(); requestAnimationFrame(loop); }; loop(); }

  // Crystal: a soft reflection that drifts with the pointer, as when you tilt a watch towards a lamp.
  const sheen = $('[data-sheen]', hero);
  if (sheen && !still && matchMedia('(pointer: fine)').matches) {
    const R = 480;
    window.addEventListener('pointermove', (e) => {
      const box = hero.getBoundingClientRect();
      const x = Math.max(-1, Math.min(1, ((e.clientX - box.left) / box.width) * 2 - 1));
      const y = Math.max(-1, Math.min(1, ((e.clientY - box.top) / box.height) * 2 - 1));
      sheen.setAttribute('cx', String(-x * R * 0.55));
      sheen.setAttribute('cy', String(-y * R * 0.55));
    }, { passive: true });
  }
}

/* ---------- Photographs that drift a little slower than the page ---------- */
function parallax() {
  if (reduced() || !('IntersectionObserver' in window)) return;
  $$('[data-parallax]').forEach((box) => {
    const img = $('img', box);
    if (!img) return;
    let frame = 0;
    const update = () => {
      frame = 0;
      const r = box.getBoundingClientRect();
      const vh = window.innerHeight;
      const travel = Math.max(-1, Math.min(1, (vh / 2 - (r.top + r.height / 2)) / (vh / 2 + r.height / 2)));
      img.style.transform = `translate3d(0, ${(travel * 5).toFixed(2)}%, 0) scale(1.12)`;
    };
    const onScroll = () => { if (!frame) frame = requestAnimationFrame(update); };
    new IntersectionObserver(([entry]) => {
      if (entry.isIntersecting) { window.addEventListener('scroll', onScroll, { passive: true }); update(); }
      else window.removeEventListener('scroll', onScroll);
    }).observe(box);
  });
}

/* ---------- Figures that count up the first time they are seen, like a totaliser hand ---------- */
function countUp() {
  if (reduced() || !('IntersectionObserver' in window)) return;
  $$('[data-count-up]').forEach((el) => {
    const value = el.textContent.trim();
    const target = Number(value.replace(/,/g, ''));
    if (!Number.isFinite(target)) return;
    const decimals = (value.split('.')[1] || '').length;
    const write = (n) => { el.textContent = n.toLocaleString('en-US', { minimumFractionDigits: decimals, maximumFractionDigits: decimals }); };
    write(0);
    const observer = new IntersectionObserver(([entry]) => {
      if (!entry.isIntersecting) return;
      observer.disconnect();
      const start = performance.now();
      const step = (now) => {
        const k = Math.min(1, (now - start) / 1800);
        write(target * (1 - (1 - k) ** 4));
        if (k < 1) requestAnimationFrame(step); else el.textContent = value;
      };
      requestAnimationFrame(step);
    }, { threshold: 0.6 });
    observer.observe(el);
  });
}

/* ---------- A gold ring that trails the pointer (desktop only) ---------- */
function luxCursor() {
  const el = $('[data-lux-cursor]');
  if (!el || !matchMedia('(hover: hover) and (pointer: fine)').matches || reduced()) return;
  const label = $('span', el);
  let x = 0; let y = 0; let cx = 0; let cy = 0; let frame = 0; let shown = false;
  const tick = () => {
    cx += (x - cx) * 0.2;
    cy += (y - cy) * 0.2;
    el.style.transform = `translate3d(${cx.toFixed(1)}px, ${cy.toFixed(1)}px, 0)`;
    frame = Math.abs(x - cx) + Math.abs(y - cy) > 0.2 ? requestAnimationFrame(tick) : 0;
  };
  const classify = (target) => {
    const tagged = target?.closest('[data-cursor]');
    const typing = target?.closest('input, textarea, [contenteditable="true"]');
    const hot = !tagged && target?.closest('a, button, [role="button"], label, select, summary');
    el.classList.toggle('is-label', Boolean(tagged));
    el.classList.toggle('is-hot', Boolean(hot));
    el.classList.toggle('is-text', Boolean(typing));
    label.textContent = tagged ? tagged.getAttribute('data-cursor') : '';
  };
  window.addEventListener('pointermove', (e) => {
    if (e.pointerType && e.pointerType !== 'mouse') return;
    x = e.clientX; y = e.clientY;
    if (!shown) { cx = x; cy = y; shown = true; el.classList.add('is-on'); }
    classify(e.target instanceof Element ? e.target : null);
    if (!frame) frame = requestAnimationFrame(tick);
  }, { passive: true });
  let looking = 0;
  window.addEventListener('scroll', () => {
    if (!shown || looking) return;
    looking = requestAnimationFrame(() => { looking = 0; classify(document.elementFromPoint(x, y)); });
  }, { passive: true });
  const leave = () => { shown = false; el.classList.remove('is-on'); };
  document.documentElement.addEventListener('pointerleave', leave);
  window.addEventListener('blur', leave);
  window.addEventListener('pointerdown', () => el.classList.add('is-down'), { passive: true });
  window.addEventListener('pointerup', () => el.classList.remove('is-down'), { passive: true });
}

/* ---------- The bag and the comparison ---------- */
function badge() {
  const count = cartCount();
  $$('[data-cart-count]').forEach((el) => { el.textContent = String(count); el.hidden = count === 0; });
}

function bag() {
  // Added straight into the cookie the server reads, so the change is there even if the page is left at once.
  $$('form[data-cart-add]').forEach((form) => {
    form.addEventListener('submit', (e) => {
      e.preventDefault();
      const id = form.elements.productId.value;
      const stock = Number(form.dataset.stock) || Infinity;
      const quantity = Math.max(1, Math.min(stock, Number(form.elements.quantity?.value) || 1));
      const items = cart();
      items.set(id, (items.get(id) || 0) + quantity);
      saveCart(items);
      badge();
      toast(form.dataset.message ? t(form.dataset.message) : `${form.dataset.name} ${t('added to your bag')}`);
    });
  });

  $$('form[data-compare-add]').forEach((form) => {
    form.addEventListener('submit', (e) => {
      e.preventDefault();
      const id = form.elements.productId.value;
      const ids = compare();
      if (ids.includes(id)) toast(t('Already in comparison'), 'info');
      else if (ids.length >= MAX_COMPARE) toast(t('You can compare up to 3 watches'), 'error');
      else {
        saveCompare([...ids, id]);
        if (form.hasAttribute('data-follow')) { window.location.assign('/compare'); return; }
        toast(t('Added to comparison'));
      }
    });
  });

  // Quantity steppers next to "Add to bag".
  $$('[data-quantity]').forEach((box) => {
    const input = $('input', box);
    const max = Number(box.dataset.max) || 999;
    $$('[data-step]', box).forEach((button) => button.addEventListener('click', () => {
      input.value = String(Math.max(1, Math.min(max, (Number(input.value) || 1) + Number(button.dataset.step))));
    }));
  });
}

/* ---------- Saved watches (favourites) ---------- */
function favorites() {
  $$('[data-favorite]').forEach((button) => {
    button.addEventListener('click', async () => {
      if (!signedIn()) { toast(t('Sign in to keep favourites'), 'info'); return; }
      const on = button.getAttribute('aria-pressed') === 'true';
      button.disabled = true;
      try {
        await api(`/api/favorites/${encodeURIComponent(button.dataset.productId)}`, { method: on ? 'DELETE' : 'PUT' });
        const now = !on;
        button.setAttribute('aria-pressed', String(now));
        $('[data-label]', button).textContent = now ? button.dataset.labelOn : button.dataset.labelOff;
        ['border-gold-dark/60', 'bg-cream', 'text-gold-dark'].forEach((c) => button.classList.toggle(c, now));
        ['hairline', 'text-ink', 'hover:border-gold-dark/50', 'hover:text-gold-dark'].forEach((c) => button.classList.toggle(c, !now));
        const heart = $('[data-heart] svg', button);
        heart?.classList.toggle('fill-gold-dark', now);
        heart?.classList.toggle('text-gold-dark', now);
      } catch (err) {
        if (err.status === 401) { window.location.assign(`/login?from=${encodeURIComponent(location.pathname)}`); return; }
        toast(t('Could not update favourites'), 'error');
      } finally {
        button.disabled = false;
      }
    });
  });
}

/* ---------- Product page: gallery, loupe, enlargement, 3D view and try-on ---------- */
function productPage() {
  const page = $('[data-product-page]');
  if (!page) return;
  const product = JSON.parse($('#product-json')?.textContent || '{}');
  const tabs = $$('[data-gallery-tab]', page);
  const tab3d = $$('[data-gallery-3d]', page);
  const photoView = $('[data-photo-view]', page);
  const view3d = $('[data-3d-view]', page);
  const main = $('[data-main-photo]', page);
  const zoom = $('[data-zoom]', page);
  const zoomImage = $('[data-zoom-image]', page);
  const tab3dButton = $('[role="tab"][data-gallery-3d]', page);
  let mounted3d = false;

  const select = (index) => {
    const showing3d = index === '3d';
    tabs.forEach((tab, i) => {
      const on = i === index;
      tab.setAttribute('aria-selected', String(on));
      tab.classList.toggle('border-gold-dark', on);
      ['border-transparent', 'opacity-55', 'hover:opacity-100'].forEach((c) => tab.classList.toggle(c, !on));
    });
    tab3dButton?.setAttribute('aria-selected', String(showing3d));
    tab3dButton?.classList.toggle('border-gold-dark', showing3d);
    tab3dButton?.classList.toggle('text-gold-dark', showing3d);
    tab3dButton?.classList.toggle('border-transparent', !showing3d);
    tab3dButton?.classList.toggle('text-charcoal/60', !showing3d);
    photoView.hidden = showing3d;
    view3d.hidden = !showing3d;
    if (showing3d && !mounted3d) {
      mounted3d = true;
      // Three.js is only downloaded when the visitor opens the 3D view.
      import('./tryon/watch3d.js').then(({ mountWatch3D }) => mountWatch3D(view3d, product)).catch(() => { mounted3d = false; });
    }
    if (!showing3d && main) {
      const src = tabs[index]?.dataset.src;
      if (src) { main.src = src; zoomImage.src = src; }
    }
  };
  tabs.forEach((tab, i) => tab.addEventListener('click', () => select(i)));
  tab3d.forEach((b) => b.addEventListener('click', () => select('3d')));

  // A watchmaker's loupe that follows the pointer over the main photograph (mouse and trackpad only).
  const LOUPE = 176;
  const POWER = 2.6;
  const loupeHost = $('[data-loupe]', page);
  const lens = $('[data-loupe-lens]', page);
  loupeHost?.addEventListener('pointermove', (e) => {
    if (!main || !main.naturalWidth || e.pointerType !== 'mouse') return;
    const box = main.getBoundingClientRect();
    const scale = Math.max(box.width / main.naturalWidth, box.height / main.naturalHeight);
    const w = main.naturalWidth * scale;
    const h = main.naturalHeight * scale;
    const ox = (box.width - w) / 2;
    const oy = (box.height - h) / 2;
    const x = e.clientX - box.left;
    const y = e.clientY - box.top;
    const host = loupeHost.getBoundingClientRect();
    lens.style.opacity = '1';
    lens.style.transform = `translate(${e.clientX - host.left - LOUPE / 2}px, ${e.clientY - host.top - LOUPE / 2}px)`;
    lens.style.backgroundImage = `url("${main.currentSrc || main.src}")`;
    lens.style.backgroundSize = `${w * POWER}px ${h * POWER}px`;
    lens.style.backgroundPosition = `${-((x - ox) * POWER - LOUPE / 2)}px ${-((y - oy) * POWER - LOUPE / 2)}px`;
  });
  loupeHost?.addEventListener('pointerleave', () => { lens.style.opacity = '0'; });

  // The enlarged photograph.
  const closeZoom = () => { zoom.hidden = true; };
  $('[data-zoom-open]', page)?.addEventListener('click', () => { if (main) zoom.hidden = false; });
  zoom?.addEventListener('click', (e) => { if (e.target !== zoomImage) closeZoom(); });
  document.addEventListener('keydown', (e) => { if (e.key === 'Escape' && zoom && !zoom.hidden) closeZoom(); });

  // The virtual try-on opens over the page (?tryon=1 keeps it on reload, like the React app did).
  const root = $('[data-tryon-root]', page);
  const openTryOn = () => {
    const url = new URL(location.href);
    url.searchParams.set('tryon', '1');
    history.replaceState(null, '', url);
    import('./tryon/tryon.js').then(({ mountTryOn }) => mountTryOn(root, product, () => {
      const back = new URL(location.href);
      back.searchParams.delete('tryon');
      history.replaceState(null, '', back);
    }));
  };
  $$('[data-tryon-open]', page).forEach((a) => a.addEventListener('click', (e) => { e.preventDefault(); openTryOn(); }));
  if (page.dataset.tryon === 'true') openTryOn();
}

/* ---------- The watch turning as the page scrolls (home) ---------- */
function watchStory() {
  const section = $('[data-watch-story]');
  if (!section) return;
  const COUNT = 240;
  const CLOSE_UP = [93, 142];
  const FRAMES_VERSION = 2;
  const isCloseUp = (i) => i >= CLOSE_UP[0] && i <= CLOSE_UP[1];
  const canvas = $('canvas', section);
  const context = canvas.getContext('2d');
  const chapters = $$('[data-chapter]', section).map((el) => ({ el, from: Number(el.dataset.from), to: Number(el.dataset.to) }));
  const still = reduced();
  const portrait = window.innerWidth < window.innerHeight;
  const unit = portrait ? 1 : 2.8;
  const step = window.innerWidth < 768 ? 2 : 1;
  const frameUrl = (i) => `/images/watch-story/${isCloseUp(i) ? (portrait ? 'tall' : 'wide') : 'story'}_${String(i).padStart(3, '0')}.webp?v=${FRAMES_VERSION}`;
  const frames = Array(COUNT).fill(null);
  let target = still ? COUNT - 1 : 0;
  let shown = target;
  let painted = null;
  let raf = 0;
  let glide = 0;
  let ratio = 1;

  const resize = () => {
    ratio = Math.min(window.devicePixelRatio || 1, 2);
    canvas.width = Math.round(canvas.clientWidth * ratio);
    canvas.height = Math.round(canvas.clientHeight * ratio);
    painted = null;
  };
  const draw = () => {
    const at = Math.round(shown);
    let image = null;
    for (let d = 0; d < COUNT && !image; d += 1) image = frames[at - d] || frames[at + d];
    if (!image || image === painted) return;
    const { width, height } = canvas;
    const top = 80 * ratio;
    const square = Math.min(width, height - top - 32 * ratio);
    const centerY = top + (height - top) / 2 - (portrait ? height * 0.09 : 0);
    const scale = image.closeUp ? square / (image.naturalWidth / unit) : square / image.naturalWidth;
    const w = image.naturalWidth * scale;
    const h = image.naturalHeight * scale;
    context.fillStyle = '#fff';
    context.fillRect(0, 0, width, height);
    context.drawImage(image, (width - w) / 2, centerY - h / 2, w, h);
    painted = image;
  };
  const tick = () => {
    glide = 0;
    const gap = target - shown;
    shown = Math.abs(gap) < 0.25 ? target : shown + gap * 0.2;
    draw();
    if (shown !== target) glide = requestAnimationFrame(tick);
  };
  const update = () => {
    raf = 0;
    const rect = section.getBoundingClientRect();
    const progress = still ? 1 : Math.min(1, Math.max(0, -rect.top / Math.max(1, rect.height - window.innerHeight)));
    target = progress * (COUNT - 1);
    if (still) shown = target;
    if (!glide) glide = requestAnimationFrame(tick);
    chapters.forEach(({ el, from, to }) => {
      const active = progress >= from && progress <= to;
      el.style.opacity = active ? '1' : '0';
      el.inert = !active;
    });
  };
  const onScroll = () => { if (!raf) raf = requestAnimationFrame(update); };
  const load = (i) => new Promise((resolve) => {
    const image = new Image();
    image.closeUp = isCloseUp(i);
    image.src = frameUrl(i);
    image.decode().then(() => { frames[i] = image; draw(); }).catch(() => {}).finally(resolve);
  });
  const loadAll = async () => {
    await load(Math.round(target));
    if (still) return;
    const coarse = [];
    const fine = [];
    for (let i = step; i < COUNT; i += step) (i % 8 === 0 ? coarse : fine).push(i);
    if (step > 1) fine.push(COUNT - 1);
    const queue = [...coarse, ...fine];
    const worker = async () => { while (queue.length) await load(queue.shift()); };
    await Promise.all(Array.from({ length: 6 }, worker));
  };
  const observer = new IntersectionObserver(([entry]) => {
    if (entry.isIntersecting) { observer.disconnect(); loadAll(); }
  }, { rootMargin: '600px' });
  observer.observe(section);
  resize();
  update();
  window.addEventListener('scroll', onScroll, { passive: true });
  window.addEventListener('resize', () => { resize(); onScroll(); });
}

/* ---------- Forms ---------- */
function forms() {
  // Filters and selects that apply as soon as they change.
  $$('form[data-auto-submit]').forEach((form) => {
    form.addEventListener('change', () => form.requestSubmit());
    // A chosen radio clicked again is cleared, as the React filters did.
    $$('input[type="radio"][data-radio-toggle]', form).forEach((radio) => {
      let was = false;
      radio.addEventListener('pointerdown', () => { was = radio.checked; });
      radio.addEventListener('click', () => {
        if (!was) return;
        radio.checked = false;
        form.requestSubmit();
      });
    });
  });

  // Search boxes that look as the visitor types (admin lists, the comparison picker).
  $$('input[data-live-search]').forEach((input) => {
    const key = `cronos-search:${location.pathname}`;
    try {
      if (sessionStorage.getItem(key)) {
        sessionStorage.removeItem(key);
        input.focus();
        const end = input.value.length;
        input.setSelectionRange(end, end);
      }
    } catch { /* focus is a convenience */ }
    let timer = 0;
    input.addEventListener('input', () => {
      clearTimeout(timer);
      timer = setTimeout(() => {
        try { sessionStorage.setItem(key, '1'); } catch { /* ignore */ }
        input.form.requestSubmit();
      }, 450);
    });
  });

  // Questions before an action that cannot be undone.
  $$('form[data-confirm]').forEach((form) => form.addEventListener('submit', (e) => {
    if (!window.confirm(form.dataset.confirm)) e.preventDefault();
  }));

  // Buttons show that the request is on its way, and cannot be pressed twice.
  $$('form[data-busy-form]').forEach((form) => form.addEventListener('submit', (e) => {
    if (e.defaultPrevented) return;
    const button = e.submitter || $('button[type="submit"]', form);
    if (!button) return;
    setTimeout(() => {
      button.disabled = true;
      $('[data-busy]', button)?.removeAttribute('hidden');
      const idle = $('[data-idle]', button);
      if (idle) idle.hidden = true;
    }, 0);
  }));

  // Stock adjustment asks how many units (admin products).
  $$('form[data-stock-prompt]').forEach((form) => form.addEventListener('submit', (e) => {
    const raw = window.prompt(form.dataset.prompt, '1');
    const delta = Number(raw);
    if (!raw || !Number.isInteger(delta) || delta === 0) { e.preventDefault(); return; }
    form.elements.delta.value = String(delta);
  }));

  // The mobile filters panel on the collection.
  $$('[data-toggle-target]').forEach((button) => button.addEventListener('click', () => {
    const target = document.getElementById(button.dataset.toggleTarget);
    target?.classList.toggle('hidden');
    target?.classList.toggle('block');
  }));

  // Dialog backdrops that close by going back to a plain page.
  $$('[data-dismiss-href]').forEach((backdrop) => {
    backdrop.addEventListener('click', (e) => { if (e.target === backdrop) window.location.assign(backdrop.dataset.dismissHref); });
    document.addEventListener('keydown', (e) => { if (e.key === 'Escape') window.location.assign(backdrop.dataset.dismissHref); });
  });

  // Demo accounts on the sign-in page (development only).
  $$('[data-demo-account]').forEach((button) => button.addEventListener('click', () => {
    $('[data-demo-email]').value = button.dataset.demoAccount;
    $('[data-demo-password]').value = button.dataset.demoSecret;
  }));
}

/* ---------- Checkout: a saved address or a new one; the return page looks again until the payment settles ---------- */
function checkout() {
  const form = $('form[data-checkout]');
  if (form) {
    const fields = $('[data-new-address]', form);
    const sync = () => {
      const choice = $('input[name="address"]:checked', form) || $('input[name="address"]', form);
      const fresh = !choice || choice.value === 'new';
      fields.hidden = !fresh;
      $$('input[data-required]', fields).forEach((input) => { input.required = fresh; });
    };
    $$('[data-address-choice]', form).forEach((radio) => radio.addEventListener('change', sync));
    sync();
  }
  const result = $('[data-testid="checkout-result"][data-next]');
  if (result?.dataset.next) setTimeout(() => window.location.replace(result.dataset.next), 2500);
}

/* ---------- Sign-out from the account menu goes through a form; nothing else to do here ---------- */

function start() {
  rememberZone();
  $$('[data-toaster] .toast').forEach(arm);
  reveal();
  menus();
  navbar();
  powerReserve();
  genevaTime();
  parallax();
  countUp();
  luxCursor();
  bag();
  favorites();
  productPage();
  watchStory();
  forms();
  checkout();
}

if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start);
else start();

export { api, errorMessage };
