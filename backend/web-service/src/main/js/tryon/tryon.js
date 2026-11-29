// Virtual try-on. Three ways in: the live camera, a photo of the wrist (taken or chosen), or a still taken from the
// camera. The watch is drawn on the device over the picture; nothing leaves it unless the customer saves the
// finished photo to their profile (tryon-service). Other watches can be tried without closing the camera.
// A port of the React TryOn component: the same engine, with the screen kept in step by sync().
import * as THREE from 'three';
import {
  Camera, Check, Download, FlipHorizontal2, ImagePlus, LoaderCircle, RefreshCw, RotateCcw, Share2, SwitchCamera, Video, X,
} from 'lucide';
import { t, signedIn } from '../lib/i18n.js';
import { api } from '../lib/api.js';
import { icon } from '../lib/icons.js';
import { buildWatch, disposeWatch } from './watchModel.js';
import { roomEnvironment, studioEnvironment } from './studio.js';
import { OneEuro, wristPose } from './handPose.js';
import { MAX_PHOTOS, designFor, savePhoto } from './designs.js';

// Firm while the hand is still (no trembling), loose as soon as it moves (no lag). Units: stage pixels.
const smoothers = () => ({ x: new OneEuro(1, 0.02), y: new OneEuro(1, 0.02), wrist: new OneEuro(0.5, 0.003) });
// MediaPipe's rotation wobbles at about 1 rad/s even when the hand is still: only faster turns loosen the filter.
const TURN_NOISE = 0.9;
const SIZES = [0.6, 1.6];
const FLIP = new THREE.Quaternion().setFromAxisAngle(new THREE.Vector3(0, 1, 0), Math.PI);
const AXIS_Z = new THREE.Vector3(0, 0, 1);
const clamp = THREE.MathUtils.clamp;
const wrapDegrees = (d) => ((((d + 180) % 360) + 360) % 360) - 180;

const ERRORS = {
  insecure: 'The camera only works on a secure connection (https). Open this page with https:// or on localhost.',
  denied: 'Camera access was not allowed. Enable it for this site in your browser and try again.',
  missing: 'We could not find a camera on this device.',
  busy: 'The camera is being used by another application. Close it and try again.',
  tracking: 'Hand tracking could not start in this browser.',
  photo: 'That file is not an image we can open.',
  model: 'The 3D view is not available on this device.',
};

/** Outline shown until the hand is found: forearm, back of the hand with the thumb on top, and where the watch goes. */
const HAND_GUIDE = `<svg viewBox="0 0 400 240" fill="none" aria-hidden="true" class="w-[min(30rem,82%)] animate-pulse" data-guide-svg>
<path d="M400 92 L270 96 C254 97 244 92 232 84 C214 70 198 52 182 50 C170 49 166 60 172 68 C178 76 170 78 150 76 L86 80 C66 82 60 100 63 114 C66 128 78 138 100 140 L150 148 C190 156 220 160 240 156 C252 153 260 152 270 152 L400 154" stroke="#fff" stroke-opacity="0.9" stroke-width="2.5" stroke-dasharray="9 7" stroke-linecap="round" stroke-linejoin="round"/>
<path d="M68 98 L148 92 M64 112 L150 110 M74 126 L150 128" stroke="#fff" stroke-opacity="0.35" stroke-width="1.5" stroke-linecap="round"/>
<circle cx="252" cy="124" r="20" stroke="#c9a94e" stroke-width="2.5"/>
<circle cx="252" cy="124" r="12" stroke="#c9a94e" stroke-opacity="0.55" stroke-width="1.5"/></svg>`;

let handsScript;
function loadHands() {
  handsScript ??= new Promise((resolve, reject) => {
    if (window.Hands) { resolve(); return; }
    const tag = document.createElement('script');
    tag.src = '/mediapipe/hands.js';
    tag.onload = resolve;
    tag.onerror = () => { handsScript = undefined; tag.remove(); reject(new Error('tracking')); };
    document.head.append(tag);
  });
  return handsScript;
}

/** Average brightness and colour of the camera picture or the photo, from a 16 × 16 thumbnail. */
function sampleLight(source, e) {
  try {
    e.probe ??= document.createElement('canvas').getContext('2d', { willReadFrequently: true });
    const c = e.probe;
    c.canvas.width = 16;
    c.canvas.height = 16;
    c.drawImage(source, 0, 0, 16, 16);
    const data = c.getImageData(0, 0, 16, 16).data;
    let r = 0; let g = 0; let b = 0;
    for (let i = 0; i < data.length; i += 4) { r += data[i]; g += data[i + 1]; b += data[i + 2]; }
    const n = (data.length / 4) * 255;
    r /= n; g /= n; b /= n;
    const color = new THREE.Color().setRGB(r, g, b, THREE.SRGBColorSpace);
    // Hue of the room without its brightness, mixed with white so a warm room only warms the highlights.
    const top = Math.max(r, g, b, 0.05);
    const tint = new THREE.Color().setRGB(r / top, g / top, b / top, THREE.SRGBColorSpace).lerp(new THREE.Color(0xffffff), 0.55);
    return { lum: 0.2126 * r + 0.7152 * g + 0.0722 * b, color, tint };
  } catch {
    return e.light;
  }
}

const blobOf = (canvas, quality = 0.92) => new Promise((resolve) => { canvas.toBlob(resolve, 'image/jpeg', quality); });
// tryon-service keeps photos of up to 3 MB, so a very detailed picture is encoded again with a little less quality.
const UPLOAD_LIMIT = 2.9 * 1024 * 1024;
const uploadBlobOf = async (canvas, quality = 0.92) => {
  const blob = await blobOf(canvas, quality);
  return blob && blob.size > UPLOAD_LIMIT && quality > 0.6 ? uploadBlobOf(canvas, quality - 0.12) : blob;
};

/** Where the watch starts when no wrist was found: in the middle, dial up, forearm across the picture. */
const middlePose = (p) => ({ position: new THREE.Vector3(), quaternion: new THREE.Quaternion(), wrist: Math.min(p.w, p.h) * 0.3 });

function h(tag, className = '', ...children) {
  const node = document.createElement(tag);
  if (className) node.className = className;
  for (const child of children) if (child !== null && child !== undefined) node.append(child);
  return node;
}

const listOf = (data) => (Array.isArray(data) ? data : data?.content ?? []);

/** Opens the try-on over the page. onClosed runs once it has been closed. */
export function mountTryOn(root, product, onClosed) {
  const canKeep = signedIn();
  const S = {
    current: product,
    choices: [product],
    phase: 'preview', // preview | starting | live | photo
    error: null,
    found: false,
    // Phones start with the back camera, pointed at the other wrist; computers with the one facing the customer.
    facing: matchMedia('(pointer: coarse)').matches ? 'environment' : 'user',
    size: 1,
    turn: 0, // photo only, degrees around the line of sight
    flipped: false,
    illustrative: false,
    photo: null, // { url, status: detecting | placed | manual }
    moved: false,
    saved: null, // saving | done | full | failed
  };
  let shareable = false;
  try { shareable = Boolean(navigator.canShare?.({ files: [new File([''], 'cronos.jpg', { type: 'image/jpeg' })] })); } catch { shareable = false; }
  const e = {};
  const opener = document.activeElement;

  /* ---------- The screen ---------- */
  const control = 'inline-flex items-center justify-center w-11 h-11 rounded-full bg-black/45 text-white backdrop-blur hover:bg-black/70 transition-colors';
  const pill = 'inline-flex items-center justify-center gap-2 rounded-full px-4 h-10 text-sm transition-colors disabled:opacity-60';
  const iconButton = (node, label, onClick, extra = '') => {
    const b = h('button', `${control} ${extra}`, icon(node, 19));
    b.type = 'button';
    b.setAttribute('aria-label', t(label));
    b.title = t(label);
    b.addEventListener('click', onClick);
    return b;
  };

  const dialog = h('div', 'fixed inset-0 z-[60] bg-ink text-white flex flex-col');
  dialog.setAttribute('role', 'dialog');
  dialog.setAttribute('aria-modal', 'true');
  dialog.setAttribute('aria-label', t('Virtual try-on'));

  const stage = h('div', 'relative flex-1 min-h-0 overflow-hidden touch-none outline-none');
  const photoImg = h('img', 'absolute inset-0 w-full h-full object-contain select-none pointer-events-none');
  photoImg.alt = t('Your photo');
  photoImg.draggable = false;
  photoImg.hidden = true;
  const video = h('video', 'absolute inset-0 w-full h-full object-cover');
  video.muted = true;
  video.playsInline = true;
  video.setAttribute('playsinline', '');
  // The video transform is the source of truth for every use of camera coordinates.
  const cameraMirrored = () => video.style.transform === 'scaleX(-1)';
  const canvas = h('canvas', 'absolute inset-0 w-full h-full');

  const nameP = h('p', 'font-serif text-xl sm:text-2xl leading-tight mt-1 truncate');
  const illustrativeP = h('p', 'text-xs text-white/65 mt-1', t('Illustrative 3D model'));
  const viewLink = h('a', 'pointer-events-auto inline-block mt-2 text-xs underline underline-offset-4 text-gold hover:text-white', t('View this watch'));
  const closeButton = iconButton(X, 'Close', () => close(), 'pointer-events-auto shrink-0');
  closeButton.replaceChildren(icon(X, 20));
  const top = h('div', 'absolute inset-x-0 top-0 p-4 sm:p-6 flex items-start justify-between gap-4 bg-gradient-to-b from-black/55 to-transparent pointer-events-none',
    h('div', 'min-w-0', h('p', 'text-[0.65rem] tracking-[0.28em] uppercase text-gold', t('Virtual try-on')), nameP, illustrativeP, viewLink),
    closeButton);

  const guide = h('div', 'pointer-events-none absolute inset-0 flex flex-col items-center justify-center gap-4 px-6');
  guide.insertAdjacentHTML('afterbegin', HAND_GUIDE);
  guide.append(h('p', 'max-w-xs text-center text-sm bg-black/55 backdrop-blur px-5 py-3 rounded-2xl',
    t('Place the back of your hand inside the outline'),
    h('span', 'block text-xs text-white/70 mt-1', t('Show the back of your hand and your whole wrist, with good light'))));
  const guideSvg = guide.querySelector('[data-guide-svg]');
  const foundStatus = h('p', 'sr-only');
  foundStatus.setAttribute('role', 'status');
  const status = (className, ...children) => { const p = h('p', className, ...children); p.setAttribute('role', 'status'); return p; };
  const startingNote = status('absolute inset-x-0 bottom-8 text-center animate-pulse', t('Starting the camera…'));
  const detectingNote = status('absolute left-1/2 top-1/2 -translate-x-1/2 -translate-y-1/2 inline-flex items-center gap-3 bg-black/60 backdrop-blur px-5 py-3 rounded-2xl text-sm',
    icon(LoaderCircle, 16, 'animate-spin'), ` ${t('Looking for your wrist…')}`);
  const manualNote = status('pointer-events-none absolute inset-x-0 bottom-5 mx-auto w-[min(22rem,88%)] text-center text-sm bg-black/60 backdrop-blur px-5 py-3 rounded-2xl',
    t('We could not find your wrist. Drag the watch onto it and adjust it.'));
  const placedNote = h('p', 'pointer-events-none absolute inset-x-0 bottom-5 text-center text-xs tracking-[0.2em] uppercase text-white/80', t('Drag the watch to move it'));

  const fileInput = h('input', 'hidden');
  fileInput.type = 'file';
  fileInput.accept = 'image/*';
  const pickFile = () => fileInput.click();

  const flipLive = iconButton(FlipHorizontal2, 'Turn the watch over', () => set({ flipped: !S.flipped }));
  const liveControls = h('div', 'absolute right-4 top-1/2 -translate-y-1/2 flex flex-col gap-3',
    iconButton(SwitchCamera, 'Switch camera', () => start(S.facing === 'user' ? 'environment' : 'user')),
    flipLive,
    iconButton(Camera, 'Take a photo', () => capture()),
    iconButton(ImagePlus, 'Use a photo', pickFile));
  const flipPhoto = iconButton(FlipHorizontal2, 'Turn the watch over', () => set({ flipped: !S.flipped }));
  const editControls = h('div', 'absolute right-4 top-1/2 -translate-y-1/2 flex flex-col gap-3',
    flipPhoto,
    iconButton(RotateCcw, 'Place it again', () => replace()),
    iconButton(ImagePlus, 'Change photo', pickFile),
    iconButton(Video, 'Back to the camera', () => start(S.facing)));

  stage.append(photoImg, video, canvas, top, guide, foundStatus, startingNote, detectingNote, manualNote, placedNote, liveControls, editControls);

  // Size and rotation sliders (the size one appears both with the camera and on a photo).
  const diameter = () => Number.parseFloat(S.current.caseDiameter) || 41;
  const sizeRows = [];
  const makeSizeRow = () => {
    const value = h('span', 'text-white/60 tabular-nums');
    const range = h('input', 'flex-1 min-w-0 accent-[#c9a94e]');
    Object.assign(range, { type: 'range', min: String(SIZES[0]), max: String(SIZES[1]), step: '0.01' });
    range.addEventListener('input', () => set({ size: Number(range.value) }));
    const realSize = h('button', 'p-2 hover:text-gold', icon(RefreshCw, 16));
    realSize.type = 'button';
    realSize.setAttribute('aria-label', t('Real size'));
    realSize.title = t('Real size');
    realSize.addEventListener('click', () => set({ size: 1 }));
    const row = h('label', 'flex items-center gap-3 text-sm',
      h('span', 'shrink-0 whitespace-nowrap min-w-[7.5rem]', `${t('Size')} `, value), range, realSize);
    sizeRows.push({ value, range });
    return row;
  };
  const turnValue = h('span', 'text-white/60 tabular-nums');
  const turnRange = h('input', 'flex-1 min-w-0 accent-[#c9a94e]');
  Object.assign(turnRange, { type: 'range', min: '-180', max: '180', step: '1' });
  turnRange.addEventListener('input', () => set({ turn: Number(turnRange.value), moved: true }));
  const turnReset = h('button', 'p-2 hover:text-gold', icon(RefreshCw, 16));
  turnReset.type = 'button';
  turnReset.setAttribute('aria-label', t('Place it again'));
  turnReset.title = t('Place it again');
  turnReset.addEventListener('click', () => set({ turn: 0 }));

  const errorP = h('p', 'text-center text-sm text-[#ffb4a8] mb-2');
  errorP.setAttribute('role', 'alert');
  const choicesList = h('ul', 'flex gap-2.5 overflow-x-auto pb-1 snap-x [scrollbar-width:none]');
  choicesList.setAttribute('aria-label', t('Try another watch'));
  const choicesBox = h('div', 'max-w-3xl mx-auto mb-3',
    h('p', 'hidden sm:block text-[0.6rem] tracking-[0.28em] uppercase text-white/55 mb-2', t('Try another watch')), choicesList);
  const liveSize = h('div', 'max-w-md mx-auto', makeSizeRow());

  const downloadButton = h('button', `${pill} bg-white/10 hover:bg-white/20`, icon(Download, 16), ` ${t('Download')}`);
  downloadButton.type = 'button';
  downloadButton.addEventListener('click', () => download());
  const shareButton = h('button', `${pill} bg-white/10 hover:bg-white/20`, icon(Share2, 16), ` ${t('Share')}`);
  shareButton.type = 'button';
  shareButton.addEventListener('click', () => share());
  const keepButton = h('button', `${pill} btn-gold`);
  keepButton.type = 'button';
  keepButton.addEventListener('click', () => keep());
  const keptLink = h('a', `${pill} bg-gold/15 text-gold`, icon(Check, 16), ` ${t('Saved to your profile')}`);
  keptLink.href = '/profile#pruebas';
  const fullP = h('p', 'text-center text-xs text-[#ffb4a8] mt-2', t('You already have {n} saved photos. Delete one in your profile to save another.').replace('{n}', String(MAX_PHOTOS)));
  fullP.setAttribute('role', 'alert');
  const failedP = h('p', 'text-center text-xs text-[#ffb4a8] mt-2', t('Could not save the photo. Please try again.'));
  failedP.setAttribute('role', 'alert');
  const photoPanel = h('div', 'max-w-3xl mx-auto',
    h('div', 'grid sm:grid-cols-2 gap-x-6', makeSizeRow(),
      h('label', 'flex items-center gap-3 text-sm', h('span', 'shrink-0 whitespace-nowrap min-w-[7.5rem]', `${t('Rotation')} `, turnValue), turnRange, turnReset)),
    h('div', 'mt-2 flex flex-wrap items-center justify-center gap-2.5', downloadButton, shareable ? shareButton : null, canKeep ? keepButton : null, canKeep ? keptLink : null),
    fullP, failedP,
    h('p', 'text-[0.7rem] text-white/55 text-center mt-2', canKeep
      ? t('The photo is processed on your device. It is only sent if you save it to your profile.')
      : t('The photo is processed on your device. Sign in to save it to your profile.')));

  const cameraButton = h('button', 'btn-solid btn-gold inline-flex items-center gap-3 disabled:opacity-60', icon(Camera, 17), ` ${t('Turn on the camera')}`);
  cameraButton.type = 'button';
  cameraButton.addEventListener('click', () => start(S.facing));
  const photoButton = h('button', 'inline-flex items-center justify-center gap-3 px-8 py-[1.05rem] text-[0.7rem] font-medium tracking-[0.26em] uppercase border border-white/35 text-white hover:bg-white/10 transition-colors disabled:opacity-60',
    icon(ImagePlus, 17), ` ${t('Use a photo')}`);
  photoButton.type = 'button';
  photoButton.addEventListener('click', pickFile);
  const previewPanel = h('div', 'flex flex-col items-center gap-3',
    h('div', 'flex flex-wrap items-center justify-center gap-3', cameraButton, photoButton),
    h('p', 'text-xs text-white/65 text-center max-w-md', t('Everything is processed on your device: nothing is recorded or sent, except a photo you decide to save to your profile.')));

  const bottom = h('div', 'px-4 sm:px-5 pt-3 pb-[max(0.9rem,env(safe-area-inset-bottom))] bg-ink border-t border-white/10',
    errorP, choicesBox, liveSize, photoPanel, previewPanel, fileInput);
  dialog.append(stage, bottom);
  (root || document.body).ownerDocument.body.append(dialog);

  const editing = () => S.phase === 'photo' && S.photo && S.photo.status !== 'detecting';

  const renderChoices = () => {
    choicesList.replaceChildren(...S.choices.map((p) => {
      const on = p.id === S.current.id;
      const img = h('img', 'w-full h-full object-cover');
      img.src = p.imageUrl;
      img.alt = '';
      img.loading = 'lazy';
      const b = h('button', `block w-14 h-14 rounded-xl overflow-hidden bg-bone ring-2 transition ${on ? 'ring-gold' : 'ring-transparent opacity-80 hover:opacity-100 hover:ring-white/40'}`, img);
      b.type = 'button';
      b.setAttribute('aria-pressed', String(on));
      b.setAttribute('aria-label', p.name);
      b.title = p.name;
      b.addEventListener('click', () => choose(p));
      return h('li', 'snap-start shrink-0', b);
    }));
  };

  /** Brings the screen in line with S. */
  const sync = () => {
    const live = S.phase === 'live';
    const camera = live || S.phase === 'starting';
    const edit = editing();
    stage.classList.toggle('cursor-grab', S.phase === 'preview');
    stage.classList.toggle('bg-[radial-gradient(circle_at_50%_40%,#3a3a55_0%,#14142a_60%,#0d0d1a_100%)]', S.phase === 'preview');
    stage.classList.toggle('cursor-move', Boolean(edit));
    if (edit) {
      stage.tabIndex = 0;
      stage.setAttribute('role', 'group');
      stage.setAttribute('aria-label', t('Drag the watch to move it'));
    } else {
      stage.removeAttribute('tabindex');
      stage.removeAttribute('role');
      stage.removeAttribute('aria-label');
    }
    photoImg.hidden = !S.photo?.url;
    if (S.photo?.url && photoImg.src !== S.photo.url) photoImg.src = S.photo.url;
    video.classList.toggle('hidden', !camera);
    // Use the transform property directly: the CSS scale utility is not reliable on webcam video in every browser.
    video.style.transform = S.facing === 'user' ? 'scaleX(-1)' : 'none';
    // The 3D canvas is mirrored exactly like the video while the camera runs: the watch is placed in the camera's own
    // (unmirrored) coordinates and both layers get the same transform, so they cannot disagree about left and right.
    canvas.style.transform = camera && cameraMirrored() ? 'scaleX(-1)' : 'none';
    // A real picture is never razor sharp: a hint of blur keeps the watch from looking pasted on.
    canvas.classList.toggle('[filter:blur(0.35px)]', live || S.phase === 'photo');

    nameP.textContent = S.current.name;
    illustrativeP.hidden = !S.illustrative;
    viewLink.hidden = S.current.id === product.id;
    viewLink.href = `/product/${encodeURIComponent(S.current.id)}`;

    guide.hidden = !(live && !S.found);
    guideSvg.style.transform = cameraMirrored() ? 'scaleX(-1)' : 'none';
    foundStatus.textContent = live && S.found ? t('Hand found') : '';
    startingNote.hidden = S.phase !== 'starting';
    detectingNote.hidden = !(S.phase === 'photo' && S.photo?.status === 'detecting');
    manualNote.hidden = !(S.phase === 'photo' && S.photo?.status === 'manual' && !S.moved);
    placedNote.hidden = !(S.phase === 'photo' && S.photo?.status === 'placed' && !S.moved);
    liveControls.hidden = !live;
    editControls.hidden = !edit;
    [flipLive, flipPhoto].forEach((b) => b.setAttribute('aria-pressed', String(S.flipped)));

    errorP.hidden = !S.error;
    errorP.textContent = S.error ? t(ERRORS[S.error]) : '';
    choicesBox.hidden = S.choices.length <= 1;
    liveSize.hidden = !live;
    photoPanel.hidden = S.phase !== 'photo';
    previewPanel.hidden = !(S.phase === 'preview' || S.phase === 'starting');
    cameraButton.disabled = S.phase === 'starting';
    photoButton.disabled = S.phase === 'starting';

    sizeRows.forEach(({ value, range }) => {
      value.textContent = `· ${Math.round(diameter() * S.size)} mm`;
      if (Number(range.value) !== S.size) range.value = String(S.size);
    });
    turnValue.textContent = `· ${Math.round(S.turn)}°`;
    if (Number(turnRange.value) !== S.turn) turnRange.value = String(S.turn);
    turnRange.disabled = !edit;
    downloadButton.disabled = !edit;
    shareButton.disabled = !edit;
    keepButton.hidden = S.saved === 'done';
    keptLink.hidden = S.saved !== 'done';
    keepButton.disabled = !edit || S.saved === 'saving';
    keepButton.replaceChildren(icon(S.saved === 'saving' ? LoaderCircle : Check, 16, S.saved === 'saving' ? 'animate-spin' : ''),
      ` ${S.saved === 'saving' ? t('Saving…') : t('Save to my profile')}`);
    fullP.hidden = S.saved !== 'full';
    failedP.hidden = S.saved !== 'failed';
  };

  const set = (patch) => {
    const before = S.current;
    Object.assign(S, patch);
    if (patch.choices || S.current !== before) renderChoices();
    if (S.current !== before) loadWatch();
    sync();
  };

  /* ---------- The camera ---------- */
  const stopCamera = () => {
    e.session = (e.session ?? 0) + 1;
    e.stream?.getTracks().forEach((track) => track.stop());
    e.stream = null;
    e.target = null;
    e.label = null;
    video.srcObject = null;
  };

  // Watches to try without leaving: the one on the page, the same maison, then the featured ones.
  Promise.all([
    api(`/api/products?brandId=${encodeURIComponent(product.brandId ?? '')}&size=12`).then(listOf).catch(() => []),
    api('/api/products/featured').then(listOf).catch(() => []),
  ]).then(([maison, featured]) => {
    if (e.closed) return;
    const seen = new Set();
    set({ choices: [product, ...maison, ...featured].filter((p) => p?.id && !seen.has(p.id) && seen.add(p.id)).slice(0, 16) });
  });

  /* ---------- The 3D scene, made once: studio look before the camera, the customer's own light afterwards ---------- */
  let renderer;
  try {
    renderer = new THREE.WebGLRenderer({ canvas, alpha: true, antialias: true, preserveDrawingBuffer: true });
  } catch {
    renderer = null;
  }
  let observer = null;
  if (renderer) {
    renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2));
    renderer.toneMapping = THREE.ACESFilmicToneMapping;
    renderer.toneMappingExposure = 1.05;
    const scene = new THREE.Scene();
    e.studio = studioEnvironment(renderer);
    e.room = roomEnvironment(renderer);
    scene.environment = e.studio;
    const key = new THREE.DirectionalLight(0xffffff, 0.9);
    key.position.set(-300, 600, 800);
    scene.add(key);
    // Picks up the colour of the room seen by the camera, so the steel is not lit by a different light than the skin.
    const room = new THREE.HemisphereLight(0xffffff, 0x404040, 0);
    scene.add(room);
    const white = new THREE.Color(0xffffff);
    const camera = new THREE.OrthographicCamera(-1, 1, 1, -1, 1, 6000);
    camera.position.z = 3000;
    const holder = new THREE.Group();
    scene.add(holder);
    Object.assign(e, { renderer, scene, camera, holder });
    e.drag = { x: 0.5, y: -0.45 };

    const resize = () => {
      const { clientWidth: w, clientHeight: hh } = stage;
      if (!w || !hh) return;
      renderer.setSize(w, hh, false);
      camera.left = -w / 2; camera.right = w / 2; camera.top = hh / 2; camera.bottom = -hh / 2;
      camera.updateProjectionMatrix();
      e.w = w; e.h = hh;
    };
    e.resize = resize;
    observer = new ResizeObserver(resize);
    observer.observe(stage);
    resize();

    const euler = new THREE.Euler();
    const spin = new THREE.Quaternion();
    const calm = matchMedia('(prefers-reduced-motion: reduce)').matches;
    let last = performance.now();
    renderer.setAnimationLoop((now) => {
      const dt = Math.min(0.1, (now - last) / 1000);
      last = now;
      const { phase: mode, size: zoom, flipped: flip, turn: degrees } = S;
      const mirrored = cameraMirrored();
      const live = mode === 'live';
      const still = mode === 'photo' ? e.photo : null;
      const real = live || Boolean(still);
      // Match the brightness and colour of the picture; the studio look is kept before the camera starts.
      const light = real && e.light;
      const ease = 1 - Math.exp(-dt * 3);
      renderer.toneMappingExposure = THREE.MathUtils.lerp(renderer.toneMappingExposure, light ? clamp(0.5 + light.lum * 1.05, 0.55, 1.15) : 1.05, ease);
      scene.environmentIntensity = THREE.MathUtils.lerp(scene.environmentIntensity, light ? 0.75 + light.lum * 0.4 : 1, ease);
      room.intensity = THREE.MathUtils.lerp(room.intensity, light ? 0.55 : 0, ease);
      if (light) {
        room.color.lerp(light.color, ease);
        key.color.lerp(light.tint, ease);
      } else {
        key.color.lerp(white, ease);
      }
      // The metal reflects the customer's surroundings, refreshed about once a second while the camera runs.
      if (live && (e.fade ?? 0) > 0.5 && video.videoWidth && now - (e.envAt ?? 0) > 900) {
        e.envAt = now;
        e.roomEnv = e.room.update(video, mirrored);
      }
      scene.environment = real && e.roomEnv ? e.roomEnv : e.studio;

      const watch = e.watch;
      if (watch) {
        watch.getObjectByName('wrist').visible = real;
        watch.getObjectByName('shadow').visible = real;
        if (live) {
          const target = e.target;
          const seen = Boolean(target) && now - target.at < 600;
          // Fades in and out instead of popping on and off when the hand is found or lost.
          e.fade = clamp((e.fade ?? 0) + (seen ? dt * 5 : -dt * 4), 0, 1);
          canvas.style.opacity = String(e.fade);
          holder.visible = e.fade > 0;
          if (seen) {
            // The pose is already smoothed per camera frame; this only fills the gaps between camera frames.
            const scale = (target.wrist / watch.userData.span) * 1.12 * zoom;
            const k = e.placed ? 1 - Math.exp(-dt * 22) : 1;
            holder.position.lerp(target.position, k);
            holder.quaternion.slerp(target.quaternion, k);
            const next = THREE.MathUtils.lerp(Math.abs(holder.scale.y), scale, k);
            holder.scale.set(mirrored ? -next : next, next, next);
            e.placed = true;
          } else if (!e.fade) {
            e.placed = false;
          }
        } else if (still) {
          // Photo: the pose found (or the middle), plus what the customer moved, turned and resized.
          canvas.style.opacity = '1';
          holder.visible = Boolean(still.pose);
          if (still.pose) {
            const s = Math.min(e.w / still.w, e.h / still.h);
            holder.position.set((still.pose.position.x + still.dx) * s, (still.pose.position.y + still.dy) * s, 0);
            holder.quaternion.copy(spin.setFromAxisAngle(AXIS_Z, THREE.MathUtils.degToRad(degrees)).multiply(still.pose.quaternion));
            if (flip) holder.quaternion.multiply(FLIP);
            holder.scale.setScalar(((still.pose.wrist * s) / watch.userData.span) * 1.12 * zoom);
          }
        } else {
          canvas.style.opacity = '1';
          holder.visible = true;
          if (!calm && !e.dragging) e.drag.x += dt * 0.35;
          holder.position.set(0, 0, 0);
          holder.quaternion.setFromEuler(euler.set(e.drag.y, Math.sin(e.drag.x) * 0.8, 0.12));
          holder.scale.setScalar((Math.min(e.w, e.h) / 100) * 1.05);
        }
      }
      renderer.render(scene, camera);
    });
  }

  // The watch itself: rebuilt when another one is chosen, without touching the camera or the photo.
  let watchRequest = 0;
  function loadWatch() {
    if (!e.renderer) { set({ error: 'model' }); return; }
    const id = ++watchRequest;
    const wanted = S.current;
    designFor(wanted).then((design) => buildWatch(wanted, design)).then((built) => {
      if (id !== watchRequest || !e.holder) { disposeWatch(built); return; }
      if (e.watch) { e.holder.remove(e.watch); disposeWatch(e.watch); }
      e.watch = built;
      e.holder.add(built);
      set({ illustrative: Boolean(built.userData.illustrative) });
    }).catch(() => { if (id === watchRequest) set({ error: 'model' }); });
  }

  /* ---------- Hand tracking ---------- */
  const hideUnreliableHand = () => {
    e.target = null;
    e.lost = true;
    if (S.found) set({ found: false });
  };
  const onResults = (results) => {
    if (e.still) { e.still(results); return; } // a photo being analysed
    const image = results.multiHandLandmarks?.[0];
    const world = results.multiHandWorldLandmarks?.[0];
    if (!image || !world || image.length < 21 || world.length < 21 || !video.videoWidth || !e.w || !e.h) {
      e.misses = (e.misses ?? 0) + 1;
      if (e.misses > 8) { if (S.found) set({ found: false }); e.lost = true; }
      return;
    }
    e.misses = 0;
    const view = { videoW: video.videoWidth, videoH: video.videoHeight, scale: Math.max(e.w / video.videoWidth, e.h / video.videoHeight) };
    const wristLandmark = image[0];
    const wristX = (wristLandmark.x - 0.5) * view.videoW * view.scale;
    const wristY = (0.5 - wristLandmark.y) * view.videoH * view.scale;
    // The visible video is centre-cropped by object-cover; ignore hands outside that crop.
    if (results.multiHandedness?.[0]?.score < 0.6 || !Number.isFinite(wristX) || !Number.isFinite(wristY)
      || Math.abs(wristX) > e.w / 2 || Math.abs(wristY) > e.h / 2) {
      hideUnreliableHand();
      return;
    }
    // One doubtful frame must not turn the watch over: a different hand has to be seen several times in a row.
    const label = results.multiHandedness?.[0]?.label;
    if (!e.label || (e.lost && label)) { e.label = label; e.lost = false; }
    e.doubt = label && label !== e.label ? (e.doubt ?? 0) + 1 : 0;
    if (e.doubt > 8) { e.label = label; e.doubt = 0; }
    // Camera coordinates as MediaPipe sees them; the canvas is mirrored with the video when the view is a selfie.
    const pose = wristPose(image, world, e.label, view, false, S.flipped);
    if (!pose) { hideUnreliableHand(); return; }
    const now = performance.now();
    // After a gap the filters start again from the new position instead of sliding from the old one.
    if (!e.target || now - e.target.at > 400) { e.smooth = smoothers(); e.target = null; e.turnSpeed = 0; }
    const dt = e.target ? (now - e.target.at) / 1000 : 0;
    const { x, y, wrist } = e.smooth;
    let quaternion = pose.quaternion;
    if (e.target) {
      // Same idea as the One Euro filter for the rotation: firm when the wrist barely turns, loose when it turns fast.
      const raw = e.target.quaternion.angleTo(pose.quaternion) / Math.max(dt, 1e-3);
      e.turnSpeed = THREE.MathUtils.lerp(e.turnSpeed ?? 0, raw, OneEuro.alpha(2, dt));
      quaternion = e.target.quaternion.clone().slerp(pose.quaternion, OneEuro.alpha(0.6 + 1.8 * Math.max(0, e.turnSpeed - TURN_NOISE), dt));
    }
    e.target = {
      position: new THREE.Vector3(x.filter(pose.position.x, dt), y.filter(pose.position.y, dt), 0),
      quaternion,
      wrist: wrist.filter(pose.wrist, dt),
      at: now,
    };
    if (now - (e.lightAt ?? 0) > 250) { e.lightAt = now; e.light = sampleLight(video, e); }
    if (!S.found) set({ found: true });
  };

  /** Hand tracking, loaded once and shared by the camera and the photos. */
  const ensureHands = () => {
    e.handsReady ??= (async () => {
      await loadHands();
      const hands = new window.Hands({ locateFile: (file) => `/mediapipe/${file}` });
      // A little more willing to find a hand than the defaults; the filters take care of the doubtful frames.
      hands.setOptions({ maxNumHands: 1, modelComplexity: 1, minDetectionConfidence: 0.5, minTrackingConfidence: 0.5 });
      hands.onResults(onResults);
      await hands.initialize();
      if (e.closed) { hands.close(); throw new Error('closed'); }
      e.hands = hands;
      return hands;
    })().catch((err) => {
      e.handsReady = null;
      throw new Error('tracking', { cause: err });
    });
    return e.handsReady;
  };

  async function start(mode) {
    set({ error: null, found: false });
    stopCamera();
    const back = e.photo ? 'photo' : 'preview';
    if (!navigator.mediaDevices?.getUserMedia) { set({ phase: back, error: window.isSecureContext ? 'missing' : 'insecure' }); return; }
    const session = e.session;
    set({ facing: mode, phase: 'starting' });
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ audio: false, video: { facingMode: { ideal: mode }, width: { ideal: 1280 }, height: { ideal: 720 } } });
      if (session !== e.session) { stream.getTracks().forEach((track) => track.stop()); return; }
      e.stream = stream;
      video.srcObject = stream;
      await video.play();
      e.resize?.(); // Ensure cover-fit dimensions are ready before the first tracking result.
      const hands = await ensureHands();
      if (session !== e.session) return;
      e.photo = null;
      set({ photo: null, saved: null, phase: 'live' });
      const track = async () => {
        if (session !== e.session) return;
        if (video.readyState >= 2 && e.lastTime !== video.currentTime) {
          e.lastTime = video.currentTime;
          try {
            e.inflight = hands.send({ image: video });
            await e.inflight;
          } catch {
            if (session === e.session) { stopCamera(); set({ phase: 'preview', error: 'tracking' }); }
            return;
          } finally {
            e.inflight = null;
          }
        }
        requestAnimationFrame(track);
      };
      track();
    } catch (err) {
      if (session !== e.session) return;
      stopCamera();
      set({
        phase: back,
        error: { NotAllowedError: 'denied', SecurityError: 'denied', NotFoundError: 'missing', OverconstrainedError: 'missing', NotReadableError: 'busy', AbortError: 'busy' }[err?.name] ?? 'tracking',
      });
    }
  }

  /* ---------- Photos ---------- */
  let shownUrl = null;
  /** Shows a picture in photo mode. p: { canvas, w, h, mirrored, pose, dx, dy } in the picture's own pixels. */
  const showPhoto = async (p, photoStatus) => {
    e.photo = p;
    e.light = sampleLight(p.canvas, e);
    e.roomEnv = e.room?.update(p.canvas, false) ?? e.roomEnv;
    const blob = await blobOf(p.canvas);
    if (e.photo !== p || !blob) return;
    if (shownUrl) URL.revokeObjectURL(shownUrl);
    shownUrl = URL.createObjectURL(blob);
    set({ photo: { url: shownUrl, status: photoStatus }, turn: 0, flipped: false, moved: false, saved: null, found: false, phase: 'photo' });
  };

  /** Finds the wrist in a still picture; null when there is no hand in it. */
  const detect = async (p) => {
    const hands = await ensureHands();
    await e.inflight?.catch(() => {});
    hands.reset();
    const once = async () => {
      let got = null;
      e.still = (results) => { got = results; };
      try { await hands.send({ image: p.canvas }); } finally { e.still = null; }
      return got?.multiHandLandmarks?.[0] && got.multiHandWorldLandmarks?.[0] ? got : null;
    };
    // The first pass finds the hand, the next ones refine its landmarks around it.
    const pass = async (left, best) => {
      if (!left) return best;
      const got = await once();
      return got ? pass(left - 1, got) : best;
    };
    const best = await pass(3, null);
    hands.reset();
    if (!best) return null;
    const view = { videoW: p.w, videoH: p.h, scale: 1 };
    return wristPose(best.multiHandLandmarks[0], best.multiHandWorldLandmarks[0], best.multiHandedness?.[0]?.label, view, p.mirrored, false);
  };

  fileInput.addEventListener('change', async () => {
    const file = fileInput.files?.[0];
    fileInput.value = '';
    if (!file) return;
    set({ error: null });
    const url = URL.createObjectURL(file);
    const img = new Image();
    img.src = url;
    try {
      await img.decode();
    } catch {
      URL.revokeObjectURL(url);
      set({ error: 'photo' });
      return;
    }
    // Phone pictures are scaled down: plenty for the screen and the saved photo, and quicker to analyse.
    const k = Math.min(1, 2048 / Math.max(img.naturalWidth, img.naturalHeight));
    const w = Math.round(img.naturalWidth * k);
    const hh = Math.round(img.naturalHeight * k);
    const picture = document.createElement('canvas');
    picture.width = w;
    picture.height = hh;
    picture.getContext('2d').drawImage(img, 0, 0, w, hh);
    URL.revokeObjectURL(url);
    stopCamera();
    const p = { canvas: picture, w, h: hh, mirrored: false, pose: null, dx: 0, dy: 0 };
    set({ size: 1 });
    await showPhoto(p, 'detecting');
    let pose = null;
    try { pose = await detect(p); } catch { pose = null; }
    if (e.photo !== p) return;
    p.pose = pose ?? middlePose(p);
    if (S.photo) set({ photo: { ...S.photo, status: pose ? 'placed' : 'manual' } });
  });

  /** Freezes the camera picture with the watch where it is, to adjust it and keep it like any photo. */
  function capture() {
    if (!video.videoWidth || !e.w || !e.watch) return;
    const k = 1 / Math.max(e.w / video.videoWidth, e.h / video.videoHeight); // picture pixels per screen pixel
    const w = Math.round(e.w * k);
    const hh = Math.round(e.h * k);
    const picture = document.createElement('canvas');
    picture.width = w;
    picture.height = hh;
    const c = picture.getContext('2d');
    const mirrored = cameraMirrored();
    if (mirrored) { c.translate(w, 0); c.scale(-1, 1); }
    c.drawImage(video, (w - video.videoWidth) / 2, (hh - video.videoHeight) / 2);
    const shown = (e.fade ?? 0) > 0.5;
    let pose = null;
    if (shown) {
      // The live pose is in camera coordinates; the still is drawn as displayed, so mirror it when the view was.
      const position = e.holder.position.clone().multiplyScalar(k);
      const quaternion = e.holder.quaternion.clone(); // already turned over if it was
      if (mirrored) {
        position.x = -position.x;
        quaternion.set(quaternion.x, -quaternion.y, -quaternion.z, quaternion.w);
      }
      pose = { position, quaternion, wrist: ((Math.abs(e.holder.scale.y) * e.watch.userData.span) / (1.12 * S.size)) * k };
    }
    stopCamera();
    const p = { canvas: picture, w, h: hh, mirrored, pose: null, dx: 0, dy: 0 };
    p.pose = pose ?? middlePose(p);
    showPhoto(p, pose ? 'placed' : 'manual');
  }

  /** The finished photo at the picture's own resolution, the watch drawn again at that size so it is as sharp. */
  const compose = () => {
    const p = e.photo;
    if (!p?.pose || !e.renderer) return null;
    const { scene, camera } = e;
    const s = Math.min(e.w / p.w, e.h / p.h);
    const out = document.createElement('canvas');
    out.width = p.w;
    out.height = p.h;
    const c = out.getContext('2d');
    c.drawImage(p.canvas, 0, 0);
    const ratio = renderer.getPixelRatio();
    renderer.setPixelRatio(1);
    renderer.setSize(p.w, p.h, false);
    camera.left = (-p.w * s) / 2; camera.right = (p.w * s) / 2; camera.top = (p.h * s) / 2; camera.bottom = (-p.h * s) / 2;
    camera.updateProjectionMatrix();
    renderer.render(scene, camera);
    // The same hint of softness as on screen, so the watch does not look pasted on.
    c.filter = `blur(${Math.min(1.2, 0.35 / s).toFixed(2)}px)`;
    c.drawImage(renderer.domElement, 0, 0, p.w, p.h);
    renderer.setPixelRatio(ratio);
    e.resize();
    renderer.render(scene, camera);
    return out;
  };

  const fileName = () => `cronos-${S.current.name.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase().replace(/[^a-z0-9]+/g, '-')}.jpg`;

  async function download() {
    const out = compose();
    const blob = out && await blobOf(out);
    if (!blob) return;
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = fileName();
    a.click();
    setTimeout(() => URL.revokeObjectURL(url), 10000);
  }

  async function share() {
    const out = compose();
    const blob = out && await blobOf(out);
    if (!blob) return;
    try {
      await navigator.share({ files: [new File([blob], fileName(), { type: 'image/jpeg' })], title: S.current.name });
    } catch (err) {
      if (err?.name !== 'AbortError') download();
    }
  }

  async function keep() {
    set({ saved: 'saving' });
    try {
      const out = compose();
      const blob = out && await uploadBlobOf(out);
      if (!blob) throw new Error('photo');
      await savePhoto(blob, S.current.id);
      set({ saved: 'done' });
    } catch (err) {
      set({ saved: err?.code === 'TOO_MANY_PHOTOS' ? 'full' : 'failed' });
    }
  }

  function replace() {
    if (e.photo) { e.photo.dx = 0; e.photo.dy = 0; }
    set({ turn: 0, size: 1, flipped: false });
  }

  function choose(p) {
    if (p.id === S.current.id) return;
    set({ current: p, saved: null });
  }

  /* ---------- Moving the watch on a photo: one finger or the mouse moves it, two fingers resize and turn it ---------- */
  const snapshot = () => {
    e.gesture = { points: [...e.pointers.values()].map((pt) => ({ ...pt })), dx: e.photo?.dx ?? 0, dy: e.photo?.dy ?? 0, size: S.size, turn: S.turn };
  };
  stage.addEventListener('pointerdown', (ev) => {
    if (ev.target.closest?.('button, a, input, label')) return;
    if (S.phase === 'preview') {
      e.dragging = { x: ev.clientX, y: ev.clientY, from: { ...e.drag } };
      stage.setPointerCapture?.(ev.pointerId);
      return;
    }
    if (!editing() || !e.photo?.pose) return;
    stage.setPointerCapture?.(ev.pointerId);
    e.pointers ??= new Map();
    e.pointers.set(ev.pointerId, { x: ev.clientX, y: ev.clientY });
    snapshot();
    if (!S.moved) set({ moved: true });
  });
  stage.addEventListener('pointermove', (ev) => {
    if (e.dragging) {
      const d = e.dragging;
      e.drag = { x: d.from.x + (ev.clientX - d.x) * 0.01, y: clamp(d.from.y + (ev.clientY - d.y) * 0.008, -1.5, 1.5) };
      return;
    }
    if (!e.pointers?.has(ev.pointerId) || !e.photo) return;
    e.pointers.set(ev.pointerId, { x: ev.clientX, y: ev.clientY });
    const g = e.gesture;
    const now = [...e.pointers.values()];
    const s = Math.min(e.w / e.photo.w, e.h / e.photo.h);
    if (now.length === 1 && g.points.length === 1) {
      e.photo.dx = g.dx + (now[0].x - g.points[0].x) / s;
      e.photo.dy = g.dy - (now[0].y - g.points[0].y) / s;
    } else if (now.length >= 2 && g.points.length >= 2) {
      const [a0, b0] = g.points;
      const [a1, b1] = now;
      const d0 = Math.hypot(b0.x - a0.x, b0.y - a0.y);
      const d1 = Math.hypot(b1.x - a1.x, b1.y - a1.y);
      const angle = Math.atan2(b1.y - a1.y, b1.x - a1.x) - Math.atan2(b0.y - a0.y, b0.x - a0.x);
      e.photo.dx = g.dx + ((a1.x + b1.x) / 2 - (a0.x + b0.x) / 2) / s;
      e.photo.dy = g.dy - ((a1.y + b1.y) / 2 - (a0.y + b0.y) / 2) / s;
      set({
        size: clamp((g.size * d1) / Math.max(d0, 1), SIZES[0], SIZES[1]),
        turn: Math.round(wrapDegrees(g.turn - THREE.MathUtils.radToDeg(angle))),
      });
    }
  });
  const up = (ev) => {
    e.dragging = null;
    if (e.pointers?.delete(ev.pointerId) && e.pointers.size) snapshot();
  };
  stage.addEventListener('pointerup', up);
  stage.addEventListener('pointercancel', up);
  stage.addEventListener('wheel', (ev) => {
    if (editing()) set({ size: clamp(S.size * Math.exp(-ev.deltaY * 0.0015), SIZES[0], SIZES[1]) });
  }, { passive: true });
  stage.addEventListener('keydown', (ev) => {
    if (!editing() || !e.photo) return;
    const s = Math.min(e.w / e.photo.w, e.h / e.photo.h);
    const step = (ev.shiftKey ? 12 : 3) / s;
    const bigger = () => set({ size: clamp(S.size + 0.03, SIZES[0], SIZES[1]) });
    const actions = {
      ArrowLeft: () => { e.photo.dx -= step; },
      ArrowRight: () => { e.photo.dx += step; },
      ArrowUp: () => { e.photo.dy += step; },
      ArrowDown: () => { e.photo.dy -= step; },
      '+': bigger,
      '=': bigger,
      '-': () => set({ size: clamp(S.size - 0.03, SIZES[0], SIZES[1]) }),
      '[': () => set({ turn: wrapDegrees(S.turn - 5) }),
      ']': () => set({ turn: wrapDegrees(S.turn + 5) }),
    };
    if (!actions[ev.key]) return;
    ev.preventDefault();
    actions[ev.key]();
    set({ moved: true });
  });

  /* ---------- Opening and closing ---------- */
  const overflow = document.body.style.overflow;
  document.body.style.overflow = 'hidden';
  const onKey = (ev) => { if (ev.key === 'Escape') close(); };
  window.addEventListener('keydown', onKey);

  function close() {
    if (e.closed) return;
    e.closed = true;
    window.removeEventListener('keydown', onKey);
    document.body.style.overflow = overflow;
    stopCamera();
    e.hands?.close?.();
    e.hands = null;
    renderer?.setAnimationLoop(null);
    observer?.disconnect();
    if (e.watch) disposeWatch(e.watch);
    e.studio?.dispose();
    e.room?.dispose();
    renderer?.dispose();
    if (shownUrl) URL.revokeObjectURL(shownUrl);
    dialog.remove();
    opener?.focus?.();
    onClosed?.();
  }

  renderChoices();
  sync();
  loadWatch();
  closeButton.focus();
}
