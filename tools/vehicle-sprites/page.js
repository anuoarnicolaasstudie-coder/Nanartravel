// The studio page: renders every vehicle, shows it as the Live Update would, and exports the sprites.
import { VEHICLES, VIEWS } from './vehicles.js';
import { load, render } from './studio.js';

const rows = document.getElementById('rows');
const status = document.getElementById('status');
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

for (const vehicle of VEHICLES) {
  const row = document.createElement('div');
  row.className = 'row';
  row.innerHTML = `<strong>${vehicle.label}</strong>`;
  rows.appendChild(row);
  const loaded = await load(vehicle);
  if (!loaded) {
    row.insertAdjacentHTML('beforeend', `<span class="missing">No model yet: add ${vehicle.file}</span>`);
    continue;
  }
  const hero = render(VIEWS.hero, vehicle, loaded);
  const track = render(VIEWS.track, vehicle, loaded);
  sprites.push({ name: `vehicle_${vehicle.id}_hero`, canvas: hero }, { name: `vehicle_${vehicle.id}_track`, canvas: track });
  const both = document.createElement('div');
  both.style.cssText = 'display:flex;flex-direction:column;gap:8px';
  both.append(card('light', hero, track), card('dark', hero, track));
  row.append(both, big(hero, 'big'), big(track, 'bigtrack'));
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
