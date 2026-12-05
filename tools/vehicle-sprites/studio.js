// Renders each vehicle model in the two fixed views with studio light and a contact shadow, as transparent sprites.
import * as THREE from 'three';
import { GLTFLoader } from 'three/addons/loaders/GLTFLoader.js';
import { RoomEnvironment } from 'three/addons/environments/RoomEnvironment.js';
import { ContactShadow } from './shadow.js';
import { SCALE, SUPERSAMPLE } from './vehicles.js';

const renderer = new THREE.WebGLRenderer({ antialias: true, alpha: true, preserveDrawingBuffer: true });
renderer.setClearColor(0x000000, 0);
renderer.toneMapping = THREE.NeutralToneMapping;
renderer.outputColorSpace = THREE.SRGBColorSpace;
const environment = new THREE.PMREMGenerator(renderer).fromScene(new RoomEnvironment(), 0.04).texture;
const loader = new GLTFLoader();

/** Loads a model and sets it on the ground with its nose at x = 0, facing +X. Null when the file is missing. */
export async function load(vehicle) {
  let gltf;
  try { gltf = await loader.loadAsync(vehicle.file); } catch { return null; }
  const model = gltf.scene;
  if (vehicle.nose < 0) model.rotation.y = Math.PI;
  model.updateMatrixWorld(true);
  const raw = new THREE.Box3().setFromObject(model);
  model.position.set(-raw.max.x, -raw.min.y, -(raw.min.z + raw.max.z) / 2);
  model.traverse((node) => {
    if (!node.isMesh) return;
    for (const material of [node.material].flat()) material.side = THREE.DoubleSide; // SketchUp faces face both ways
  });
  const scene = new THREE.Scene();
  scene.environment = environment;
  scene.add(model);
  const box = new THREE.Box3().setFromObject(model);
  const size = box.getSize(new THREE.Vector3());
  const key = new THREE.DirectionalLight(0xffffff, 1.1);
  key.position.set(-size.y * 2, size.y * 6, size.z * 4);
  scene.add(key);
  const front = Math.min(vehicle.frontLength * 1.6, size.x);
  const shadow = new ContactShadow(renderer, scene, front, size.z * 2.2, size.y * 0.7,
    new THREE.Vector3(-front / 2, 0, 0));
  shadow.update(3);
  return { scene, size, shadow };
}

/** Camera for a view, from model-viewer style angles (theta from the front, phi from straight above). */
function cameraFor(view, vehicle, size, aspect) {
  if (view.orthographic) {
    const h = size.z * (vehicle.trackHeight ?? 1.9), w = h * aspect;
    const camera = new THREE.OrthographicCamera(-w / 2, w / 2, h / 2, -h / 2, 0.1, size.y * 40);
    camera.position.set(-w / 2 + w * 0.05, size.y * 20, 0); // nose just inside the right edge
    camera.up.set(0, 0, -1);
    camera.lookAt(camera.position.x, 0, 0);
    return camera;
  }
  // Framed on the front, by the vehicle's height: the nose fills the picture and the body runs out to the left,
  // as the car in a ride app's Live Activity.
  const H = size.y;
  const target = new THREE.Vector3(-H * vehicle.heroFocus, H * (vehicle.heroY ?? 0.42), 0);
  const theta = THREE.MathUtils.degToRad(view.theta + 90); // the front faces +X, not +Z
  const phi = THREE.MathUtils.degToRad(view.phi);
  const dir = new THREE.Vector3(Math.sin(phi) * Math.sin(theta), Math.cos(phi), Math.sin(phi) * Math.cos(theta));
  const camera = new THREE.PerspectiveCamera(22, aspect, 0.1, 1000);
  camera.position.copy(target).addScaledVector(dir, H * vehicle.heroDistance);
  camera.lookAt(target);
  return camera;
}

/** One sprite as a canvas of exactly widthDp x heightDp x SCALE pixels, transparent around the vehicle. */
export function render(view, vehicle, loaded) {
  const w = view.widthDp * SCALE, h = view.heightDp * SCALE;
  renderer.setPixelRatio(1);
  renderer.setSize(w * SUPERSAMPLE, h * SUPERSAMPLE, false);
  renderer.setRenderTarget(null);
  renderer.clear();
  renderer.render(loaded.scene, cameraFor(view, vehicle, loaded.size, w / h));
  const out = document.createElement('canvas');
  out.width = w; out.height = h;
  const ctx = out.getContext('2d');
  ctx.imageSmoothingQuality = 'high';
  ctx.drawImage(renderer.domElement, 0, 0, w, h);
  // The vehicle runs on out of the picture to the left: let it fade instead of cutting off.
  const fadeFrac = view.orthographic ? (vehicle.fadeTrack ?? 0.45) : (vehicle.fadeHero ?? 0.3);
  const fade = ctx.createLinearGradient(0, 0, w * fadeFrac, 0);
  fade.addColorStop(0, 'rgba(0,0,0,0)');
  fade.addColorStop(1, 'rgba(0,0,0,1)');
  ctx.globalCompositeOperation = 'destination-in';
  ctx.fillStyle = fade;
  ctx.fillRect(0, 0, w, h);
  return out;
}
