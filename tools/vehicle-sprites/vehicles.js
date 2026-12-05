// The vehicles of the Live Update and the two fixed camera views they are rendered in.
// A model whose file is missing shows as such in the studio and is skipped on export.
// nose: the end of the model that is its front along X (+1 = the highest X). frontLength: how much of the vehicle,
// in model units, gets a contact shadow. heroFocus: how far behind the nose, in vehicle heights, the header view
// aims. heroDistance: the camera's distance in vehicle heights (smaller is closer).
export const VEHICLES = [
  { id: 'ns_ic', label: 'NS Intercity (VIRM)', file: 'models/ns_ic_virm.glb', nose: 1, frontLength: 9, heroFocus: 1.6, heroDistance: 5.7, mapHalfLength: 5.4, map3dScale: 1.05, map3dY: 0.32 },
  { id: 'ns_spr', label: 'NS Sprinter (SLT)', file: 'models/ns_spr_slt.glb', nose: 1, frontLength: 5.5, heroFocus: 1.8, heroDistance: 5.9, mapHalfLength: 3.4, map3dScale: 1.05, map3dY: 0.32 },
  { id: 'uov_bus', label: 'U-OV bus (Urbino 15)', file: 'models/utrecht_uov_bus.glb', nose: 1, frontLength: 10, heroFocus: 1.5, heroDistance: 5.5, heroY: 0.44, trackHeight: 1.65, map3dScale: 1.04, map3dY: 0.32 },
  { id: 'gvb_bus', label: 'GVB bus (Citea)', file: 'models/gvb_bus_citea.glb', nose: 1, frontLength: 10, heroFocus: 1.5, heroDistance: 5.5, heroY: 0.44, trackHeight: 1.65, map3dScale: 1.04, map3dY: 0.32 },
  { id: 'gvb_tram', label: 'GVB tram (15G)', file: 'models/gvb_tram_15g.glb', nose: 1, frontLength: 15, heroFocus: 1.35, heroDistance: 4.7, heroY: 0.36, trackHeight: 1.85, mapHalfLength: 8.5, map3dScale: 1.05, map3dY: 0.28 },
  { id: 'htm_bus', label: 'HTM bus (eCitaro G)', file: 'models/htm_bus_ecitaro.glb', nose: 1, frontLength: 12, heroFocus: 1.5, heroDistance: 5.5, heroY: 0.44, trackHeight: 1.65, map3dScale: 1.04, map3dY: 0.32 },
  { id: 'htm_tram', label: 'HTM tram (Avenio)', file: 'models/htm_tram_avenio.glb', nose: 1, frontLength: 15, heroFocus: 1.25, heroDistance: 4.5, heroY: 0.33, trackHeight: 1.85, mapHalfLength: 9.2, map3dScale: 1.05, map3dY: 0.26 },
  { id: 'ret_metro', label: 'RET metro (SG3)', file: 'models/ret_metro.glb', nose: 1, frontLength: 16, heroFocus: 1.30, heroDistance: 4.5, heroY: 0.34, trackHeight: 1.85, mapHalfLength: 9.0, map3dScale: 1.05, map3dY: 0.26 },
  { id: 'ret_tram', label: 'RET tram (Citadis)', file: 'models/ret_tram.glb', nose: 1, frontLength: 15, heroFocus: 1.35, heroDistance: 4.7, heroY: 0.36, trackHeight: 1.85, mapHalfLength: 8.6, map3dScale: 1.05, map3dY: 0.28 },
  { id: 'ret_bus', label: 'RET bus (Citea)', file: 'models/ret_bus.glb', nose: 1, frontLength: 10, heroFocus: 1.5, heroDistance: 5.5, heroY: 0.44, trackHeight: 1.65, map3dScale: 1.04, map3dY: 0.32 },
  { id: 'gvb_metro', label: 'GVB metro (M7)', file: 'models/gvb_metro.glb', nose: 1, frontLength: 16, heroFocus: 1.65, heroDistance: 5.5, heroY: 0.42, trackHeight: 1.85, mapHalfLength: 9.5, map3dScale: 1.05, map3dY: 0.32 },
  { id: 'uov_tram', label: 'U-OV tram (Urbos 100)', file: 'models/uov_tram.glb', nose: 1, frontLength: 15, heroFocus: 1.20, heroDistance: 4.3, heroY: 0.32, trackHeight: 1.85, mapHalfLength: 8.8, map3dScale: 1.05, map3dY: 0.25 },
  { id: 'rnet_bus', label: 'R-net bus (Citea)', file: 'models/rnet_bus.glb', nose: 1, frontLength: 10, heroFocus: 1.5, heroDistance: 5.5, heroY: 0.44, trackHeight: 1.65, map3dScale: 1.04, map3dY: 0.32 },
  { id: 'arriva_bus', label: 'Arriva bus (Citea)', file: 'models/arriva_bus.glb', nose: 1, frontLength: 10, heroFocus: 1.5, heroDistance: 5.5, heroY: 0.44, trackHeight: 1.65, map3dScale: 1.04, map3dY: 0.32 },
  { id: 'connexxion_bus', label: 'Connexxion bus (Citea)', file: 'models/connexxion_bus.glb', nose: 1, frontLength: 10, heroFocus: 1.5, heroDistance: 5.5, heroY: 0.44, trackHeight: 1.65, map3dScale: 1.04, map3dY: 0.32 },
  { id: 'arriva_flirt', label: 'Arriva train (FLIRT 3)', file: 'models/arriva_flirt.glb', nose: 1, frontLength: 18, heroFocus: 1.35, heroDistance: 4.4, heroY: 0.32, trackHeight: 1.85, mapHalfLength: 9.8, map3dScale: 1.05, map3dY: 0.26 },
  { id: 'keolis_blauwnet_flirt', label: 'Blauwnet Keolis (FLIRT 3)', file: 'models/keolis_blauwnet_flirt.glb', nose: 1, frontLength: 18, heroFocus: 1.35, heroDistance: 4.5, heroY: 0.32, trackHeight: 1.85, mapHalfLength: 9.8, map3dScale: 1.05, map3dY: 0.26 },
  { id: 'ns_icng', label: 'NS ICNG (Coradia)', file: 'models/ns_icng.glb', nose: 1, frontLength: 20, heroFocus: 1.30, heroDistance: 4.3, heroY: 0.31, trackHeight: 1.85, mapHalfLength: 10.2, map3dScale: 1.05, map3dY: 0.25 },
  { id: 'ns_sng', label: 'NS SNG (Civity)', file: 'models/ns_sng.glb', nose: 1, frontLength: 18, heroFocus: 1.35, heroDistance: 4.4, heroY: 0.32, trackHeight: 1.85, mapHalfLength: 9.8, map3dScale: 1.05, map3dY: 0.26 },
];

// Camera angles in model-viewer's camera-orbit terms (theta, phi), for a vehicle whose front faces the viewer at
// theta 0. The studio turns them into a camera for vehicles that face +X.
export const VIEWS = {
  // Header (large icon): the 3/4 front-left studio angle of a ride app's Live Activity. 96 x 64 dp.
  hero: { widthDp: 96, heightDp: 64, theta: -35, phi: 75, orthographic: false },
  // The vehicle on the progress line: straight from above, nose to the right. The tracker box is 40 x 20 dp.
  track: { widthDp: 40, heightDp: 20, theta: 90, phi: 0, orthographic: true },
};

export const MAP_VIEWS = {
  map2d: { widthDp: 26, heightDp: 52 },
  map3d: { widthDp: 60, heightDp: 60, phi: 55, frames: 12 },
};

// xxxhdpi is 4 pixels per dp: the sprites go into res/drawable-xxxhdpi and Android scales them down for every phone.
export const SCALE = 4;

// Rendered this many times larger, then scaled down: clean edges without relying on the GPU's multisampling.
export const SUPERSAMPLE = 2;
