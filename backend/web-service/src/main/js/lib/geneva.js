const ZONE = 'Europe/Zurich'; // Geneva keeps Swiss time
const parts = new Intl.DateTimeFormat('en-GB', { timeZone: ZONE, hour: '2-digit', minute: '2-digit', second: '2-digit', hourCycle: 'h23' });

/** Hours, minutes, seconds and milliseconds in Geneva right now, whatever the visitor's own time zone. */
export function genevaNow(date = new Date()) {
  const p = Object.fromEntries(parts.formatToParts(date).map((x) => [x.type, Number(x.value)]));
  return { h: p.hour, m: p.minute, s: p.second, ms: date.getMilliseconds() };
}

export const ROMAN = ['', 'I', 'II', 'III', 'IV', 'V', 'VI', 'VII', 'VIII', 'IX', 'X', 'XI', 'XII'];

export function clock(withSeconds) {
  const { h, m, s } = genevaNow();
  const pad = (n) => String(n).padStart(2, '0');
  return withSeconds ? `${pad(h)}:${pad(m)}:${pad(s)}` : `${pad(h)}:${pad(m)}`;
}
