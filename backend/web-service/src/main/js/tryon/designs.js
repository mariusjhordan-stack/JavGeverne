// tryon-service: the 3D design of every watch and the try-on photos a customer keeps in their profile.
// The camera picture never leaves the device; only a finished photo is sent, when the customer saves it.
import { api } from '../lib/api.js';

let designs;

/** Design of every watch, asked once per page. If the service cannot be reached the watches are drawn plainly. */
export function watchDesigns() {
  designs ??= api('/api/tryon/designs', { timeout: 6000 })
    .then((list) => new Map((list ?? []).map((d) => [d.productId, d.traits])))
    .catch(() => {
      designs = undefined; // try again next time
      return new Map();
    });
  return designs;
}

export const designFor = async (product) => (await watchDesigns()).get(product.id) ?? {};

export const MAX_PHOTOS = 24;

export function savePhoto(blob, productId) {
  const form = new FormData();
  form.append('image', blob, 'cronos-tryon.jpg');
  form.append('productId', productId);
  return api('/api/tryon/photos', { method: 'POST', body: form, timeout: 30000 });
}
