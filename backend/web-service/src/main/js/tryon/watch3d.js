// The watch in 3D on the product page, on the same ivory light table as the photographs.
// On its own it sways gently, dial forward; the visitor turns it all the way round with the mouse, a finger
// (sideways, so the page still scrolls) or the arrow keys, and it keeps a little momentum when let go.
// Same model as the virtual try-on, without the camera. It only draws while it is on screen.
import * as THREE from 'three';
import { Rotate3d, RotateCcw } from 'lucide';
import { t } from '../lib/i18n.js';
import { icon } from '../lib/icons.js';
import { buildWatch, disposeWatch } from './watchModel.js';
import { studioEnvironment } from './studio.js';
import { designFor } from './designs.js';

const START = { yaw: -0.3, pitch: -0.3, phase: 0 };
const SWAY = 0.75; // on its own it sways this far each way, so the dial stays in view
const PACE = 0.45; // speed of the sway
const clamp = THREE.MathUtils.clamp;
const shownYaw = (v) => v.yaw + (v.auto ? Math.sin(v.phase) * SWAY : 0);

function el(tag, className, text) {
  const node = document.createElement(tag);
  if (className) node.className = className;
  if (text !== undefined) node.textContent = text;
  return node;
}

/** Draws the watch inside host (the [data-3d-view] box of the product page). */
export function mountWatch3D(host, product) {
  const stage = el('div', 'relative spotlight overflow-hidden select-none cursor-grab active:cursor-grabbing touch-pan-y w-full');
  stage.style.aspectRatio = '4 / 5';
  stage.setAttribute('role', 'group');
  stage.setAttribute('aria-roledescription', t('3D view'));
  stage.setAttribute('aria-label', `${product.name}. ${t('Use the arrow keys to turn it.')}`);
  stage.tabIndex = 0;
  stage.dataset.cursor = t('Turn');

  const canvas = el('canvas', 'absolute inset-0 w-full h-full transition-opacity duration-700 opacity-0');
  const loading = el('p', 'absolute inset-0 grid place-items-center text-[0.62rem] tracking-[0.3em] uppercase text-charcoal/50');
  loading.setAttribute('role', 'status');
  const loadingInner = el('span', 'flex flex-col items-center gap-4');
  const spinner = el('span', 'w-10 h-10 rounded-full border border-gold-dark/25 border-t-gold-dark animate-spin');
  spinner.setAttribute('aria-hidden', 'true');
  loadingInner.append(spinner, t('Loading…'));
  loading.append(loadingInner);
  const illustrative = el('p', 'pointer-events-none absolute top-4 left-4 text-[0.56rem] tracking-[0.28em] uppercase text-charcoal/50', t('Illustrative 3D model'));
  illustrative.hidden = true;
  const hint = el('p', 'pointer-events-none absolute bottom-4 left-4 inline-flex items-center gap-2 text-[0.58rem] tracking-[0.26em] uppercase text-charcoal/55');
  hint.append(icon(Rotate3d, 15, 'text-gold-dark', 1.4), ` ${t('Drag to turn it')}`);
  hint.hidden = true;
  // Top corner: the bottom right of the screen belongs to the advisor's button on phones.
  const resetButton = el('button', 'absolute top-3 right-3 grid place-items-center w-9 h-9 rounded-full border border-gold-dark/40 bg-bone/80 text-gold-dark backdrop-blur hover:bg-bone transition-colors');
  resetButton.type = 'button';
  resetButton.setAttribute('aria-label', t('Reset view'));
  resetButton.title = t('Reset view');
  resetButton.append(icon(RotateCcw, 15));
  resetButton.hidden = true;
  stage.append(canvas, loading, illustrative, hint, resetButton);
  host.replaceChildren(stage);

  const fail = () => {
    loading.remove();
    const message = el('p', 'absolute inset-0 grid place-items-center px-10 text-center text-sm text-charcoal/65', t('The 3D view is not available on this device.'));
    message.setAttribute('role', 'alert');
    stage.append(message);
  };

  const v = { ...START, vx: 0, auto: true, drag: null };
  let ready = false;
  let renderer;
  try {
    renderer = new THREE.WebGLRenderer({ canvas, alpha: true, antialias: true });
  } catch {
    fail();
    return;
  }
  renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2));
  renderer.toneMapping = THREE.ACESFilmicToneMapping;
  renderer.toneMappingExposure = 1.05;
  const scene = new THREE.Scene();
  scene.environment = studioEnvironment(renderer);
  const key = new THREE.DirectionalLight(0xffffff, 0.9);
  key.position.set(-300, 600, 800);
  scene.add(key);
  const camera = new THREE.OrthographicCamera(-1, 1, 1, -1, 1, 6000);
  camera.position.z = 3000;
  const holder = new THREE.Group();
  scene.add(holder);
  const euler = new THREE.Euler();
  const still = matchMedia('(prefers-reduced-motion: reduce)').matches;
  let w = 0;
  let h = 0;
  let last = 0;

  designFor(product).then((design) => buildWatch(product, design)).then((watch) => {
    // The wrist and the shadow on the skin belong to the try-on only.
    watch.getObjectByName('wrist').visible = false;
    watch.getObjectByName('shadow').visible = false;
    holder.add(watch);
    illustrative.hidden = !watch.userData.illustrative;
    loading.remove();
    canvas.classList.replace('opacity-0', 'opacity-100');
    hint.hidden = false;
    ready = true;
  }).catch(fail);

  const frame = (now) => {
    const dt = last ? Math.min(0.1, (now - last) / 1000) : 0;
    last = now;
    if (!v.drag) {
      if (v.auto && !still) v.phase += dt * PACE;
      v.yaw += v.vx * dt;
      v.vx *= Math.exp(-dt * 3.5);
    }
    holder.quaternion.setFromEuler(euler.set(v.pitch, shownYaw(v), 0));
    // About 70 mm of watch and bracelet fill the narrow side of the frame.
    holder.scale.setScalar((Math.min(w, h) / 100) * 1.08);
    renderer.render(scene, camera);
  };

  const resize = () => {
    w = stage.clientWidth;
    h = stage.clientHeight;
    if (!w || !h) return;
    renderer.setSize(w, h, false);
    camera.left = -w / 2; camera.right = w / 2; camera.top = h / 2; camera.bottom = -h / 2;
    camera.updateProjectionMatrix();
  };
  new ResizeObserver(resize).observe(stage);
  resize();

  // Off screen (or with the photographs shown instead) it costs nothing: the loop stops and starts again.
  new IntersectionObserver(([entry]) => {
    last = 0;
    renderer.setAnimationLoop(entry.isIntersecting ? frame : null);
  }).observe(stage);

  // From here on the visitor is in control: the sway stops where it was, without a jump.
  const takeOver = () => {
    if (v.auto) { v.yaw = shownYaw(v); v.auto = false; }
    if (ready) resetButton.hidden = false;
  };

  stage.addEventListener('pointerdown', (e) => {
    if (resetButton.contains(e.target)) return;
    takeOver();
    v.vx = 0;
    v.drag = { x: e.clientX, y: e.clientY, yaw: v.yaw, pitch: v.pitch, lastX: e.clientX, lastAt: performance.now() };
    stage.setPointerCapture?.(e.pointerId);
  });
  stage.addEventListener('pointermove', (e) => {
    const d = v.drag;
    if (!d) return;
    v.yaw = d.yaw + (e.clientX - d.x) * 0.012;
    v.pitch = clamp(d.pitch + (e.clientY - d.y) * 0.008, -1.3, 1.3);
    const now = performance.now();
    const dt = (now - d.lastAt) / 1000;
    if (dt > 0.004) {
      v.vx = clamp(((e.clientX - d.lastX) * 0.012) / dt, -9, 9);
      d.lastX = e.clientX;
      d.lastAt = now;
    }
  });
  const up = () => {
    // A release after holding still should not fling the watch.
    if (v.drag && performance.now() - v.drag.lastAt > 90) v.vx = 0;
    v.drag = null;
  };
  stage.addEventListener('pointerup', up);
  stage.addEventListener('pointercancel', up);
  stage.addEventListener('keydown', (e) => {
    const turn = { ArrowLeft: [-0.25, 0], ArrowRight: [0.25, 0], ArrowUp: [0, -0.15], ArrowDown: [0, 0.15] }[e.key];
    if (!turn) return;
    e.preventDefault();
    takeOver();
    v.vx = 0;
    v.yaw += turn[0];
    v.pitch = clamp(v.pitch + turn[1], -1.3, 1.3);
  });
  resetButton.addEventListener('click', () => {
    Object.assign(v, START, { vx: 0, auto: true, drag: null });
    resetButton.hidden = true;
  });
}
