/**
 * What the visitor reads prices and dates in. LanguageProvider keeps it current; components that
 * call money() re-render with the language context, so a change shows everywhere at once.
 */
export const LOCALES = { es: 'es-PE', en: 'en-US', fr: 'fr-FR', de: 'de-CH', it: 'it-IT', pt: 'pt-BR', zh: 'zh-CN' };
export const CURRENCIES = [
  { code: 'PEN', symbol: 'S/', name: 'Peruvian soles' },
  { code: 'USD', symbol: '$', name: 'US dollars' },
  { code: 'EUR', symbol: '€', name: 'Euros' },
];
/** Units of each currency per US dollar. Indicative only: the store prices and charges in USD. */
export const RATES = { USD: 1, PEN: 3.38, EUR: 0.86 };
export const RATES_DATE = '2026-11';
export const display = { language: 'es', currency: 'USD' };

export const locale = () => LOCALES[display.language] || 'en-US';

/** An amount exactly as charged or recorded, in its own currency (orders, payments, admin). */
export const moneyExact = (value, currency = 'USD') =>
  new Intl.NumberFormat(locale(), { style: 'currency', currency, maximumFractionDigits: Number(value) % 1 === 0 ? 0 : 2 }).format(Number(value || 0));

/** An amount already in the given currency (by default the visitor's), rounded like a price list. */
export const amountIn = (value, currency = display.currency) =>
  // Most locales have no symbol for the sol and would print "PEN"; Peru writes "S/" before the amount.
  currency === 'PEN'
    ? `S/ ${new Intl.NumberFormat(locale(), { maximumFractionDigits: 0 }).format(value)}`
    : new Intl.NumberFormat(locale(), { style: 'currency', currency, maximumFractionDigits: 0 }).format(value);

/** A catalogue price shown in the visitor's currency, rounded like a price list. */
export const money = (value, currency = 'USD') => {
  const to = display.currency;
  if (to === currency || !RATES[to] || !RATES[currency]) return moneyExact(value, currency);
  return amountIn((Number(value || 0) / RATES[currency]) * RATES[to], to);
};

/** True when prices are being shown converted from the currency the store charges in. */
export const converted = (currency = 'USD') => display.currency !== currency;

export const shortId = (id) => `#${String(id || '').slice(0, 8).toUpperCase()}`;

export const dateTime = (value) => (value ? new Date(value).toLocaleString(locale(), { dateStyle: 'medium', timeStyle: 'short' }) : '');

/** "41mm" and "41" both read as "41 mm". */
export const withUnit = (value, unit) => {
  if (!value) return null;
  const text = String(value).trim();
  return new RegExp(`${unit}$`, 'i').test(text) ? text.replace(new RegExp(`\\s*${unit}$`, 'i'), ` ${unit}`) : `${text} ${unit}`;
};

export const ORDER_STATUS = {
  PENDING: { label: 'Awaiting payment', tone: 'amber' },
  PAYMENT_PENDING: { label: 'Payment in process', tone: 'amber' },
  PAYMENT_FAILED: { label: 'Payment not completed', tone: 'red' },
  PAID: { label: 'Paid', tone: 'green' },
  PROCESSING: { label: 'Preparing', tone: 'blue' },
  SHIPPED: { label: 'Shipped', tone: 'blue' },
  DELIVERED: { label: 'Delivered', tone: 'green' },
  CANCELLED: { label: 'Cancelled', tone: 'gray' },
  REFUNDED: { label: 'Refunded', tone: 'gray' },
};

/** Colour of each payment state, in the same palette as orders. */
export const PAYMENT_TONE = { PENDING: 'amber', IN_PROCESS: 'blue', APPROVED: 'green', REJECTED: 'red', CANCELLED: 'gray', REFUNDED: 'gray' };

export const statusLabel = (status) => ORDER_STATUS[status]?.label || status;
