// Copies the Lucide icons the templates use into one JSON file that the server inlines (no icon font, no request).
import { mkdirSync, readFileSync, writeFileSync } from 'node:fs';

const NAMES = ['shopping-bag', 'user', 'menu', 'x', 'log-out', 'package', 'shield', 'chevron-down', 'arrow-right', 'arrow-down',
  'search', 'sliders-horizontal', 'chevron-left', 'chevron-right', 'check', 'plus', 'minus', 'heart', 'bar-chart-3', 'scan-line',
  'info', 'rotate-3d', 'trash-2', 'arrow-left', 'loader-2', 'clock', 'check-circle-2', 'x-circle', 'download', 'layout-dashboard',
  'watch', 'boxes', 'clipboard-list', 'users', 'credit-card', 'rotate-ccw',
  'wallet', 'waves', 'gift', 'timer', 'arrow-up', 'arrow-up-right', 'upload', 'share-2', 'camera', 'image', 'sparkles', 'eye', 'refresh-cw', 'zoom-in', 'move', 'star', 'filter', 'map-pin', 'lock', 'truck', 'award', 'gem', 'external-link', 'alert-triangle', 'save', 'pencil', 'edit-3', 'scale', 'calendar'];
const dir = new URL('../../../../node_modules/lucide-static/icons/', import.meta.url);
const out = new URL('../../../../target/classes/', import.meta.url);
const icons = {};
for (const name of NAMES) {
  const svg = readFileSync(new URL(`${name}.svg`, dir), 'utf8');
  // Only the drawing is kept; the server writes the <svg> element with the size and class each place needs.
  icons[name] = svg.slice(svg.indexOf('>', svg.indexOf('<svg')) + 1, svg.lastIndexOf('</svg>')).replace(/\s*\n\s*/g, '');
}
mkdirSync(out, { recursive: true });
writeFileSync(new URL('icons.json', out), JSON.stringify(icons));
