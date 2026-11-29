// The bag and the comparison live in cookies the server reads too (session/Visitor.java), written here at once so
// that leaving the page straight after a click never loses the change.
const YEAR = 365 * 24 * 3600;
const ID = /^[A-Za-z0-9-]{1,64}$/;
export const MAX_COMPARE = 3;

function read(name) {
  const entry = document.cookie.split('; ').find((c) => c.startsWith(`${name}=`));
  if (!entry) return '';
  try { return decodeURIComponent(entry.slice(name.length + 1).replace(/\+/g, ' ')); } catch { return ''; }
}

function write(name, value) {
  document.cookie = `${name}=${encodeURIComponent(value)}; Path=/; Max-Age=${value ? YEAR : 0}; SameSite=Lax`;
}

export function cart() {
  const items = new Map();
  for (const part of read('cronos-cart').split(/[,|]/)) {
    const [id, qty] = part.split(':');
    const n = Number.parseInt(qty, 10);
    if (ID.test(id || '') && n > 0 && n < 1000) items.set(id, (items.get(id) || 0) + n);
  }
  return items;
}

export function saveCart(items) {
  write('cronos-cart', [...items].filter(([, n]) => n > 0).map(([id, n]) => `${id}:${n}`).join('|'));
}

export const cartCount = () => [...cart().values()].reduce((a, b) => a + b, 0);

export function compare() {
  const ids = [];
  for (const id of read('cronos-compare').split(/[,|]/)) {
    if (ID.test(id) && !ids.includes(id) && ids.length < MAX_COMPARE) ids.push(id);
  }
  return ids;
}

export const saveCompare = (ids) => write('cronos-compare', ids.join('|'));

/** The visitor's own time zone, so dates on the server's pages are written in it. */
export function rememberZone() {
  try {
    const zone = Intl.DateTimeFormat().resolvedOptions().timeZone;
    if (zone && read('cronos-tz') !== zone) write('cronos-tz', zone);
  } catch { /* the server's default zone is used */ }
}
