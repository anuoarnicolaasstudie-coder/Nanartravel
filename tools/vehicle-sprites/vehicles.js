// The vehicles of the Live Update and the two fixed camera views they are rendered in.
// A model whose file is missing shows as such in the studio and is skipped on export.
// nose: the end of the model that is its front along X (+1 = the highest X). frontLength: how much of the vehicle,
// in model units, gets a contact shadow. heroFocus: how far behind the nose, in vehicle heights, the header view
// aims. heroDistance: the camera's distance in vehicle heights (smaller is closer).
export const VEHICLES = [
  { id: 'ns_ic', label: 'NS Intercity (VIRM)', file: 'models/ns_ic_virm.glb', nose: 1, frontLength: 9, heroFocus: 1.6, heroDistance: 5.7 },
  { id: 'ns_spr', label: 'NS Sprinter (SLT)', file: 'models/ns_spr_slt.glb', nose: 1, frontLength: 5.5, heroFocus: 1.8, heroDistance: 5.9 },
  { id: 'uov_bus', label: 'U-OV bus', file: 'models/uov_bus.glb', nose: 1, frontLength: 10, heroFocus: 1.4, heroDistance: 5.6 },
  { id: 'gvb_tram', label: 'GVB tram', file: 'models/gvb_tram.glb', nose: 1, frontLength: 10, heroFocus: 1.6, heroDistance: 5.4 },
  { id: 'ret_metro', label: 'RET metro', file: 'models/ret_metro.glb', nose: 1, frontLength: 10, heroFocus: 1.6, heroDistance: 5.4 },
];

// Camera angles in model-viewer's camera-orbit terms (theta, phi), for a vehicle whose front faces the viewer at
// theta 0. The studio turns them into a camera for vehicles that face +X.
export const VIEWS = {
  // Header (large icon): the 3/4 front-left studio angle of a ride app's Live Activity. 96 x 64 dp.
  hero: { widthDp: 96, heightDp: 64, theta: -35, phi: 75, orthographic: false },
  // The vehicle on the progress line: straight from above, nose to the right. The tracker box is 40 x 20 dp.
  track: { widthDp: 40, heightDp: 20, theta: 90, phi: 0, orthographic: true },
};

// xxxhdpi is 4 pixels per dp: the sprites go into res/drawable-xxxhdpi and Android scales them down for every phone.
export const SCALE = 4;

// Rendered this many times larger, then scaled down: clean edges without relying on the GPU's multisampling.
export const SUPERSAMPLE = 2;
