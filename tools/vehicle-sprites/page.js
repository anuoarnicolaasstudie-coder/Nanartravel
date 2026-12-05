// The studio page: renders every vehicle, shows it as the Live Update would, and exports the sprites.
import { MAP_VIEWS, VEHICLES, VIEWS } from './vehicles.js';
import { load, render } from './studio.js';
import { loadMap, renderMap2d, renderMap3d } from './map_studio.js';

const rows = document.getElementById('rows');
const status = document.getElementById('status');
const params = new URLSearchParams(location.search);
const only = params.get('only')?.split(',').filter(Boolean);
const views = new Set((params.get('views') || 'hero,track').split(',').filter(Boolean));
const targets = only?.length ? VEHICLES.filter((v) => only.includes(v.id)) : VEHICLES;
const sprites = []; // { name, canvas }

function card(theme, hero, track) {
  const el = document.createElement('div');
  el.className = `card ${theme}`;
  const line = document.createElement('div');
  line.className = 'track';
  const t = document.createElement('canvas'); t.width = track.width; t.height = track.height;
  t.getContext('2d').drawImage(track, 0, 0);
  const h = document.createElement('canvas'); h.width = hero.width; h.height = hero.height; h.className = 'hero';
  h.getContext('2d').drawImage(hero, 0, 0);
  line.appendChild(t);
  el.append(line, h);
  return el;
}

function big(canvas, cls) {
  const c = document.createElement('canvas'); c.width = canvas.width; c.height = canvas.height; c.className = cls;
  c.getContext('2d').drawImage(canvas, 0, 0);
  return c;
}

for (const vehicle of targets) {
  const row = document.createElement('div');
  row.className = 'row';
  row.innerHTML = `<strong>${vehicle.label}</strong>`;
  rows.appendChild(row);
  if (views.has('hero') || views.has('track')) {
    const loaded = await load(vehicle);
    if (!loaded) {
      row.insertAdjacentHTML('beforeend', `<span class="missing">No model yet: add ${vehicle.file}</span>`);
      continue;
    }
    const hero = views.has('hero') ? render(VIEWS.hero, vehicle, loaded) : null;
    const track = views.has('track') ? render(VIEWS.track, vehicle, loaded) : null;
    if (hero) sprites.push({ name: `vehicle_${vehicle.id}_hero`, canvas: hero });
    if (track) sprites.push({ name: `vehicle_${vehicle.id}_track`, canvas: track });
    if (hero && track) {
      const both = document.createElement('div');
      both.style.cssText = 'display:flex;flex-direction:column;gap:8px';
      both.append(card('light', hero, track), card('dark', hero, track));
      row.append(both, big(hero, 'big'), big(track, 'bigtrack'));
    }
  }
  if (views.has('map2d') || views.has('map3d')) {
    const mapLoaded = await loadMap(vehicle);
    if (!mapLoaded) continue;
    if (views.has('map2d')) sprites.push({ name: `vehicle_${vehicle.id}_map2d`, canvas: renderMap2d(MAP_VIEWS.map2d, vehicle, mapLoaded) });
    if (views.has('map3d')) sprites.push({ name: `vehicle_${vehicle.id}_map3d`, canvas: renderMap3d(MAP_VIEWS.map3d, vehicle, mapLoaded) });
  }
}
status.textContent = `${sprites.length} sprites ready`;
window.studioReady = true;

async function exportAll() {
  const saved = [];
  for (const { name, canvas } of sprites) {
    const blob = await new Promise((resolve) => canvas.toBlob(resolve, 'image/png'));
    const answer = await fetch(`/save/${name}.png`, { method: 'POST', body: blob });
    saved.push(answer.ok ? name : `${name} failed`);
  }
  status.textContent = `Saved ${saved.length}: ${saved.join(', ')}`;
  return saved;
}
window.exportAll = exportAll;
document.getElementById('export').addEventListener('click', exportAll);
if (params.get('autoexport') === '1') {
  const saved = await exportAll();
  await fetch('/done', { method: 'POST', body: JSON.stringify(saved) });
}
