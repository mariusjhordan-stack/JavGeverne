// Lucide icons for markup built in the browser (the server writes its own from icons.json).
import { createElement } from 'lucide';

export function icon(node, size = 16, className = '', strokeWidth = 2) {
  const svg = createElement(node);
  svg.setAttribute('width', String(size));
  svg.setAttribute('height', String(size));
  svg.setAttribute('stroke-width', String(strokeWidth));
  svg.setAttribute('aria-hidden', 'true');
  if (className) svg.setAttribute('class', className);
  return svg;
}
