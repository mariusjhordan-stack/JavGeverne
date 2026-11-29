import * as THREE from 'three';

/** Dark room with soft boxes: gives polished steel the bright and dark bands of a studio photograph. */
export function studioEnvironment(renderer) {
  const scene = new THREE.Scene();
  const room = new THREE.Mesh(new THREE.SphereGeometry(20, 32, 16), new THREE.MeshBasicMaterial({ color: 0x5e6064, side: THREE.BackSide }));
  scene.add(room);
  const panel = (w, h, x, y, z, strength) => {
    const mesh = new THREE.Mesh(new THREE.PlaneGeometry(w, h), new THREE.MeshBasicMaterial({ color: new THREE.Color(strength, strength, strength), side: THREE.DoubleSide }));
    mesh.position.set(x, y, z);
    mesh.lookAt(0, 0, 0);
    scene.add(mesh);
  };
  panel(14, 7, 0, 13, 5, 3.2);
  panel(5, 14, -13, 2, 6, 2.2);
  panel(3, 12, 14, 0, 4, 1.6);
  panel(10, 3, 0, -12, 7, 0.9);
  panel(9, 7, -5, 5, 14, 1.5);
  panel(6, 3, 6, -3, 14, 1.1);
  panel(3, 8, -9, -5, 12, 1.2);
  panel(16, 1.6, 0, 1, 15, 0.12);
  panel(2, 12, 9, 0, 11, 0.15);
  const pmrem = new THREE.PMREMGenerator(renderer);
  const target = pmrem.fromScene(scene, 0.02);
  pmrem.dispose();
  scene.traverse((o) => { o.geometry?.dispose(); o.material?.dispose(); });
  return target.texture;
}

/**
 * Reflections of the place the customer is in. The camera picture (or the photo), blurred, is put on the walls
 * of a box around the watch: behind it what the camera sees; in front the same picture, since the room the
 * customer faces is not on camera (the usual stand-in); ceiling, floor and sides from the picture's edges.
 * One soft box stays, so polished steel keeps a crisp highlight. Everything happens on the device.
 */
export function roomEnvironment(renderer) {
  const canvas = document.createElement('canvas');
  canvas.width = 192;
  canvas.height = 108;
  const c = canvas.getContext('2d');
  const picture = new THREE.CanvasTexture(canvas);
  picture.colorSpace = THREE.SRGBColorSpace;
  const wall = new THREE.MeshBasicMaterial({ map: picture, side: THREE.DoubleSide });
  wall.color.setScalar(1.35); // a camera picture is darker than the light that reaches the watch
  const scene = new THREE.Scene();
  // [x, y, z, rotation axis, angle, window on the picture: u0, v0, u1, v1]
  const walls = [
    [0, 0, -10, 'y', 0, 0, 0, 1, 1],
    [0, 0, 10, 'y', Math.PI, 0, 0, 1, 1],
    [0, 10, 0, 'x', Math.PI / 2, 0, 0.72, 1, 1],
    [0, -10, 0, 'x', -Math.PI / 2, 0, 0, 1, 0.28],
    [-10, 0, 0, 'y', Math.PI / 2, 0, 0, 0.28, 1],
    [10, 0, 0, 'y', -Math.PI / 2, 0.72, 0, 1, 1],
  ];
  for (const [x, y, z, axis, angle, u0, v0, u1, v1] of walls) {
    const geometry = new THREE.PlaneGeometry(20, 20);
    const uv = geometry.attributes.uv;
    for (let i = 0; i < uv.count; i++) uv.setXY(i, u0 + uv.getX(i) * (u1 - u0), v0 + uv.getY(i) * (v1 - v0));
    const mesh = new THREE.Mesh(geometry, wall);
    mesh.position.set(x, y, z);
    mesh.rotation[axis] = angle;
    scene.add(mesh);
  }
  const box = new THREE.Mesh(new THREE.PlaneGeometry(11, 4.5), new THREE.MeshBasicMaterial({ color: new THREE.Color(2.2, 2.2, 2.2), side: THREE.DoubleSide }));
  box.position.set(-3, 9.4, 4);
  box.lookAt(0, 0, 0);
  scene.add(box);
  const pmrem = new THREE.PMREMGenerator(renderer);
  let target = null;

  return {
    /** source: video, canvas or image; mirrored when it is shown mirrored on screen. Returns the new environment. */
    update(source, mirrored) {
      const w = source.videoWidth || source.width;
      const h = source.videoHeight || source.height;
      if (!w || !h) return target?.texture ?? null;
      const k = Math.max(canvas.width / w, canvas.height / h);
      c.save();
      // Softened colours: the room in front of the customer is only guessed, so it must not tint the steel too much.
      c.filter = 'blur(3px) saturate(0.7)';
      if (mirrored) { c.translate(canvas.width, 0); c.scale(-1, 1); }
      c.drawImage(source, (canvas.width - w * k) / 2, (canvas.height - h * k) / 2, w * k, h * k);
      c.restore();
      picture.needsUpdate = true;
      const next = pmrem.fromScene(scene, 0.04);
      target?.dispose();
      target = next;
      return target.texture;
    },
    dispose() {
      target?.dispose();
      pmrem.dispose();
      picture.dispose();
      scene.traverse((o) => { o.geometry?.dispose(); if (o.material !== wall) o.material?.dispose(); });
      wall.dispose();
    },
  };
}
