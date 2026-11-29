// Calls to the store's own /api proxy. The server adds the session token; the page adds its CSRF token.
const csrf = () => document.querySelector('meta[name="csrf"]')?.content || '';

export class ApiError extends Error {
  constructor(status, body) {
    super(body?.message || `HTTP ${status}`);
    this.status = status;
    this.code = body?.code;
    this.body = body;
  }
}

export async function api(path, { method = 'GET', body, json = true, signal, timeout = 25000 } = {}) {
  const headers = { 'X-CSRF-Token': csrf(), Accept: 'application/json' };
  let payload = body;
  if (body !== undefined && !(body instanceof FormData) && json) {
    headers['Content-Type'] = 'application/json';
    payload = JSON.stringify(body);
  }
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeout);
  signal?.addEventListener('abort', () => controller.abort());
  try {
    const response = await fetch(path, { method, headers, body: payload, credentials: 'same-origin', signal: controller.signal });
    const text = await response.text();
    let data = null;
    try { data = text ? JSON.parse(text) : null; } catch { data = null; }
    if (!response.ok) throw new ApiError(response.status, data);
    return data;
  } finally {
    clearTimeout(timer);
  }
}

/** The message the server gave, or the fallback. */
export const errorMessage = (err, fallback = 'Something went wrong. Please try again.') =>
  (err instanceof ApiError && err.body?.message) || fallback;
