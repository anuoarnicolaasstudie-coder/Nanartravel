// Renders centered top-down (map2d) and 12-angle perspective (map3d) vehicle sprites for Google Maps markers.
import * as THREE from 'three';
import { GLTFLoader } from 'three/addons/loaders/GLTFLoader.js';
import { RoomEnvironment } from 'three/addons/environments/RoomEnvironment.js';
import { ContactShadow } from './shadow.js';
import { SCALE, SUPERSAMPLE } from './vehicles.js';

const renderer = new THREE.WebGLRenderer({ antialias: true, alpha: true, preserveDrawingBuffer: true });
renderer.localClippingEnabled = true;
renderer.setClearColor(0x000000, 0);
renderer.toneMapping = THREE.NeutralToneMapping;
renderer.outputColorSpace = THREE.SRGBColorSpace;
const environment = new THREE.PMREMGenerator(renderer).fromScene(new RoomEnvironment(), 0.04).texture;
const loader = new GLTFLoader();

function prepMaterials(root, plane) {
  root.traverse((node) => {
    if (!node.isMesh) return;
    const mats = [node.material].flat().map((orig) => {
      const m = plane ? orig.clone() : orig;
      m.side = THREE.DoubleSide;
      if (plane) m.clippingPlanes = [plane];
      return m;
    });
    node.material = Array.isArray(node.material) ? mats : mats[0];
  });
}

export async function loadMap(vehicle) {
  let gltf;
  try { gltf = await loader.loadAsync(vehicle.file); } catch { return null; }
  const model = gltf.scene;
  if (vehicle.nose < 0) model.rotation.y = Math.PI;
  model.updateMatrixWorld(true);
  const raw = new THREE.Box3().setFromObject(model);
  const size = raw.getSize(new THREE.Vector3());
  const cx = (raw.min.x + raw.max.x) / 2, cz = (raw.min.z + raw.max.z) / 2;
  const scene = new THREE.Scene();
  scene.environment = environment;
  let mapLen = size.x;
  if (vehicle.mapHalfLength) {
    const L = vehicle.mapHalfLength;
    mapLen = L * 2;
    const rear = model.clone(true);
    prepMaterials(model, new THREE.Plane(new THREE.Vector3(1, 0, 0), 0));
    model.position.set(L - raw.max.x, -raw.min.y, -cz);
    prepMaterials(rear, new THREE.Plane(new THREE.Vector3(-1, 0, 0), 0));
    rear.rotation.y = Math.PI;
    rear.position.set(raw.max.x - L, -raw.min.y, cz);
    scene.add(model, rear);
  } else {
    prepMaterials(model, null);
    model.position.set(-cx, -raw.min.y, -cz);
    scene.add(model);
  }
  const key = new THREE.DirectionalLight(0xffffff, 1.1);
  key.position.set(-size.y * 2, size.y * 6, size.z * 4);
  const fill = new THREE.DirectionalLight(0xffffff, 0.55);
  fill.position.set(size.y * 2, size.y * 5, -size.z * 4);
  scene.add(key, fill);
  const shadow = new ContactShadow(renderer, scene, mapLen * 1.18, size.z * 2.0, size.y * 0.7, new THREE.Vector3(0, 0, 0));
  if (vehicle.mapHalfLength) {
    const L = vehicle.mapHalfLength;
    shadow.depth.clippingPlanes = [new THREE.Plane(new THREE.Vector3(-1, 0, 0), L), new THREE.Plane(new THREE.Vector3(1, 0, 0), L)];
  }
  shadow.update(3);
  return { scene, size, mapLen };
}

export function renderMap2d(view, vehicle, loaded) {
  const w = view.widthDp * SCALE, h = view.heightDp * SCALE, aspect = w / h;
  const camH = Math.max(loaded.mapLen * (vehicle.map2dPad ?? 1.18), (loaded.size.z * 1.45) / aspect), camW = camH * aspect;
  const camera = new THREE.OrthographicCamera(-camW / 2, camW / 2, camH / 2, -camH / 2, 0.1, loaded.size.y * 40);
  camera.position.set(0, loaded.size.y * 20, 0);
  camera.up.set(1, 0, 0);
  camera.lookAt(0, 0, 0);
  renderer.setPixelRatio(1);
  renderer.setSize(w * SUPERSAMPLE, h * SUPERSAMPLE, false);
  renderer.setRenderTarget(null);
  renderer.clear();
  renderer.render(loaded.scene, camera);
  const out = document.createElement('canvas');
  out.width = w; out.height = h;
  const ctx = out.getContext('2d');
  ctx.imageSmoothingQuality = 'high';
  ctx.drawImage(renderer.domElement, 0, 0, w, h);
  return out;
}

export function renderMap3d(view, vehicle, loaded) {
  const frames = view.frames, fw = view.widthDp * SCALE, fh = view.heightDp * SCALE;
  const out = document.createElement('canvas');
  out.width = fw * frames; out.height = fh;
  const ctx = out.getContext('2d');
  ctx.imageSmoothingQuality = 'high';
  const camera = new THREE.PerspectiveCamera(26, fw / fh, 0.1, 1000);
  const phi = THREE.MathUtils.degToRad(view.phi);
  const radius = Math.hypot(loaded.mapLen * 0.5, loaded.size.z * 0.35, loaded.size.y * 0.35);
  const dist = (radius / Math.sin(THREE.MathUtils.degToRad(13))) * (vehicle.map3dScale ?? 1.08);
  const target = new THREE.Vector3(0, loaded.size.y * (vehicle.map3dY ?? 0.30), 0);
  renderer.setPixelRatio(1);
  renderer.setSize(fw * SUPERSAMPLE, fh * SUPERSAMPLE, false);
  renderer.setRenderTarget(null);
  for (let i = 0; i < frames; i++) {
    const a = THREE.MathUtils.degToRad(i * (360 / frames));
    const dir = new THREE.Vector3(-Math.sin(phi) * Math.cos(a), Math.cos(phi), Math.sin(phi) * Math.sin(a));
    camera.position.copy(target).addScaledVector(dir, dist);
    camera.up.set(0, 1, 0);
    camera.lookAt(target);
    renderer.clear();
    renderer.render(loaded.scene, camera);
    ctx.drawImage(renderer.domElement, i * fw, 0, fw, fh);
  }
  return out;
}
