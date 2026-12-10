/* =========================================================
   Maprog para iPhone (web app instalable, PWA)
   Misma cuenta y mismas rutas que la app Android: usa el mismo
   proyecto de Supabase (supabase/schema.sql).
   Licencia GPL-3.0 · © Iván Parrado (@iparsan)
   ========================================================= */
'use strict';

const VERSION = '1.3.3';
const SB_URL = 'https://hfsddqiybpzvhubdfuse.supabase.co';
// Clave pública (anon). La seguridad la ponen las políticas RLS.
const SB_KEY = 'eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6Imhmc2RkcWl5YnB6dmh1YmRmdXNlIiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTU3NzMxMDEsImV4cCI6MjExMTM0OTEwMX0.i4ztOmY2ZKUFtDn6fJGoaTAZKGjBrj--wUrsIEkDxPI';

let sb = null;
try {
  if (window.supabase) sb = window.supabase.createClient(SB_URL, SB_KEY, { auth: { persistSession: true, autoRefreshToken: true, storageKey: 'maprog-auth' } });
} catch (e) { console.warn('Supabase no disponible', e); }

// ---------------- Datos fijos (los mismos que en Android) ----------------
const ACTIVITIES = [
  ['hiking', 'Senderismo', '🥾'], ['trekking', 'Trekking', '🎒'], ['running', 'Carrera', '🏃'],
  ['trail_running', 'Trail running', '⛰️'], ['mtb', 'Bicicleta de montaña', '🚵'], ['road_bike', 'Ciclismo', '🚴'],
  ['walking', 'Paseo', '🚶'], ['mountaineering', 'Alpinismo', '🧗'], ['ski', 'Esquí de montaña', '⛷️'],
  ['snowshoe', 'Raquetas de nieve', '❄️'], ['kayak', 'Kayak', '🛶'], ['horse', 'A caballo', '🐎'],
  ['car', 'Coche / 4x4', '🚙'], ['moto', 'Moto', '🏍️'],
];
const act = (k) => ACTIVITIES.find((a) => a[0] === k) || ACTIVITIES[0];
const DIFF = ['Fácil', 'Moderado', 'Difícil', 'Muy difícil', 'Solo expertos'];
const diffLabel = (n) => DIFF[(n || 2) - 1] || DIFF[1];
const WPT_TYPES = [
  ['generic', '📍 Punto'], ['summit', '🏔️ Cima'], ['pass', '⛰️ Collado'], ['viewpoint', '👁️ Mirador'],
  ['fountain', '💧 Fuente'], ['intersection', '🔀 Cruce'], ['bridge', '🌉 Puente'], ['river', '🏞️ Río'],
  ['lake', '🌊 Lago'], ['waterfall', '💦 Cascada'], ['shelter', '🛖 Refugio'], ['parking', '🅿️ Aparcamiento'],
  ['picnic', '🧺 Merendero'], ['monument', '🏛️ Monumento'], ['danger', '⚠️ Peligro'], ['photo', '📷 Foto'],
];
const wptLabel = (t) => (WPT_TYPES.find((w) => w[0] === t) || WPT_TYPES[0])[1];
const wptEmoji = (t) => wptLabel(t).split(' ')[0];
const SORTS = [
  ['popular', 'Más populares'], ['rank', 'Mejor puntuadas'], ['recent', 'Más recientes'],
  ['short', 'Más cortas'], ['long', 'Más largas'], ['easy', 'Más fáciles'],
];
const SPAIN = {
  'Andalucía': ['Almería', 'Cádiz', 'Córdoba', 'Granada', 'Huelva', 'Jaén', 'Málaga', 'Sevilla'],
  'Aragón': ['Huesca', 'Teruel', 'Zaragoza'], 'Asturias': ['Asturias'], 'Illes Balears': ['Illes Balears'],
  'Canarias': ['Las Palmas', 'Santa Cruz de Tenerife'], 'Cantabria': ['Cantabria'],
  'Castilla-La Mancha': ['Albacete', 'Ciudad Real', 'Cuenca', 'Guadalajara', 'Toledo'],
  'Castilla y León': ['Ávila', 'Burgos', 'León', 'Palencia', 'Salamanca', 'Segovia', 'Soria', 'Valladolid', 'Zamora'],
  'Cataluña': ['Barcelona', 'Girona', 'Lleida', 'Tarragona'], 'Comunitat Valenciana': ['Alicante', 'Castellón', 'Valencia'],
  'Extremadura': ['Badajoz', 'Cáceres'], 'Galicia': ['A Coruña', 'Lugo', 'Ourense', 'Pontevedra'],
  'Comunidad de Madrid': ['Madrid'], 'Región de Murcia': ['Murcia'], 'Navarra': ['Navarra'],
  'País Vasco': ['Álava', 'Bizkaia', 'Gipuzkoa'], 'La Rioja': ['La Rioja'], 'Ceuta': ['Ceuta'], 'Melilla': ['Melilla'],
};
const FEED_COLS = 'id,user_id,username,name,description,activity,difficulty,distance_m,elev_gain_m,elev_loss_m,max_ele_m,min_ele_m,moving_time_s,total_time_s,circular,start_lat,start_lon,cover_url,photo_count,waypoint_count,claps_count,comments_count,trail_rank,created_at,source,trail_type,trail_kind,ref,province,community,town,operator,source_url,attribution,cover_attribution,cover_page';

// ---------------- Utilidades ----------------
const $ = (s, r = document) => r.querySelector(s);
const $$ = (s, r = document) => [...r.querySelectorAll(s)];
const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const isIOS = /iPad|iPhone|iPod/.test(navigator.userAgent) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1);
const isStandalone = () => window.navigator.standalone === true || matchMedia('(display-mode: standalone)').matches;

function toast(msg, ms = 2600) {
  const t = document.createElement('div');
  t.className = 'toast'; t.textContent = msg;
  document.body.appendChild(t);
  setTimeout(() => t.remove(), ms);
}

const Fmt = {
  km: (m) => (m < 1000 ? `${Math.round(m)} m` : `${(m / 1000).toFixed(2).replace('.', ',')} km`),
  m: (m) => `${Math.round(m || 0)} m`,
  dur(s) {
    s = Math.max(0, Math.floor(s)); const h = Math.floor(s / 3600), mi = Math.floor((s % 3600) / 60), se = s % 60;
    const p = (n) => String(n).padStart(2, '0');
    return h > 0 ? `${h}:${p(mi)}:${p(se)}` : `${p(mi)}:${p(se)}`;
  },
  hm(s) { const h = Math.floor(s / 3600), mi = Math.floor((s % 3600) / 60); return h > 0 ? `${h} h ${mi} min` : `${mi} min`; },
  date(d) { try { return new Date(d).toLocaleDateString('es-ES', { day: 'numeric', month: 'short', year: 'numeric' }); } catch { return ''; } },
  num1: (n) => (n || 0).toFixed(1).replace('.', ','),
};

// ---------------- Cálculos del track (igual que TrackMath.kt) ----------------
const TM = {
  dist(lat1, lon1, lat2, lon2) {
    const R = 6371000, r = Math.PI / 180;
    const dLat = (lat2 - lat1) * r, dLon = (lon2 - lon1) * r;
    const h = Math.sin(dLat / 2) ** 2 + Math.cos(lat1 * r) * Math.cos(lat2 * r) * Math.sin(dLon / 2) ** 2;
    return 2 * R * Math.atan2(Math.sqrt(h), Math.sqrt(1 - h));
  },
  d: (a, b) => TM.dist(a.lat, a.lon, b.lat, b.lon),
  /** Desnivel con histéresis de 4 m: el GPS tiene mucho ruido en altura. */
  stats(pts, threshold = 4) {
    const s = { distanceM: 0, elevGainM: 0, elevLossM: 0, maxEleM: 0, minEleM: 0, totalTimeS: 0, movingTimeS: 0, circular: false };
    if (!pts.length) return s;
    let ref = pts[0].ele || 0, moving = 0;
    s.maxEleM = s.minEleM = pts[0].ele || 0;
    for (let i = 1; i < pts.length; i++) {
      const a = pts[i - 1], b = pts[i], d = TM.d(a, b);
      s.distanceM += d;
      const dt = Math.round(((b.time || 0) - (a.time || 0)) / 1000);
      if (dt >= 1 && dt <= 600 && d / dt > 0.14) moving += dt;
      const e = b.ele || 0;
      s.maxEleM = Math.max(s.maxEleM, e); s.minEleM = Math.min(s.minEleM, e);
      const diff = e - ref;
      if (diff >= threshold) { s.elevGainM += diff; ref = e; } else if (diff <= -threshold) { s.elevLossM -= diff; ref = e; }
    }
    const f = pts[0].time || 0, l = pts[pts.length - 1].time || 0;
    s.totalTimeS = f > 0 && l > 0 ? Math.round((l - f) / 1000) : 0;
    s.movingTimeS = moving > 0 ? moving : s.totalTimeS;
    s.circular = pts.length > 10 && TM.d(pts[0], pts[pts.length - 1]) < 150;
    return s;
  },
  cumulative(pts) { const out = []; let acc = 0; pts.forEach((p, i) => { if (i) acc += TM.d(pts[i - 1], p); out.push(acc); }); return out; },
  nearest(pts, lat, lon, from = 0, win = Infinity) {
    let best = -1, bestD = Infinity; const end = Math.min(pts.length, from + win);
    for (let i = Math.max(0, from); i < end; i++) { const d = TM.dist(pts[i].lat, pts[i].lon, lat, lon); if (d < bestD) { bestD = d; best = i; } }
    return [best, bestD];
  },
  simplify(pts, minD = 5) {
    if (pts.length < 3) return pts;
    const out = [pts[0]];
    for (let i = 1; i < pts.length - 1; i++) if (TM.d(out[out.length - 1], pts[i]) >= minD) out.push(pts[i]);
    out.push(pts[pts.length - 1]); return out;
  },
};

// ---------------- GPX 1.1 ----------------
const Gpx = {
  write(name, desc, activity, pts, wpts) {
    const x = (s) => esc(s);
    let o = '<?xml version="1.0" encoding="UTF-8"?>\n<gpx version="1.1" creator="Maprog" xmlns="http://www.topografix.com/GPX/1/1">\n';
    o += `  <metadata><name>${x(name)}</name>${desc ? `<desc>${x(desc)}</desc>` : ''}</metadata>\n`;
    for (const w of wpts || []) o += `  <wpt lat="${w.lat}" lon="${w.lon}"><ele>${w.ele || 0}</ele><name>${x(w.name)}</name>${w.description ? `<desc>${x(w.description)}</desc>` : ''}<type>${x(w.type || 'generic')}</type></wpt>\n`;
    o += `  <trk><name>${x(name)}</name><type>${x(activity || 'hiking')}</type><trkseg>\n`;
    for (const p of pts) o += `    <trkpt lat="${p.lat}" lon="${p.lon}"><ele>${(p.ele || 0).toFixed(1)}</ele>${p.time ? `<time>${new Date(p.time).toISOString().replace(/\.\d{3}Z$/, 'Z')}</time>` : ''}</trkpt>\n`;
    return o + '  </trkseg></trk>\n</gpx>\n';
  },
  parse(text) {
    const doc = new DOMParser().parseFromString(text, 'application/xml');
    if (doc.getElementsByTagName('parsererror').length) throw new Error('El archivo no es un GPX válido');
    const all = (n, r = doc) => [...r.getElementsByTagNameNS('*', n)];
    const txt = (el, n) => { const c = el && all(n, el)[0]; return c ? c.textContent.trim() : ''; };
    const pt = (el) => ({ lat: +el.getAttribute('lat'), lon: +el.getAttribute('lon'), ele: parseFloat(txt(el, 'ele')) || 0, time: Date.parse(txt(el, 'time')) || 0 });
    let points = all('trkpt').map(pt);
    if (!points.length) points = all('rtept').map(pt);
    points = points.filter((p) => isFinite(p.lat) && isFinite(p.lon));
    const waypoints = all('wpt').map((w) => {
      const t = txt(w, 'type').toLowerCase();
      return { ...pt(w), name: txt(w, 'name') || 'Punto', description: txt(w, 'desc'), type: WPT_TYPES.some((x) => x[0] === t) ? t : 'generic', photo: null };
    });
    const meta = all('metadata')[0], trk = all('trk')[0];
    const name = (meta && [...meta.children].find((c) => c.localName === 'name')?.textContent) || (trk && [...trk.children].find((c) => c.localName === 'name')?.textContent) || '';
    const type = trk ? ([...trk.children].find((c) => c.localName === 'type')?.textContent || '').trim() : '';
    return { name: name.trim(), description: txt(meta, 'desc'), points, waypoints, activity: ACTIVITIES.some((a) => a[0] === type) ? type : 'hiking' };
  },
};

async function shareFile(filename, text, mime = 'application/gpx+xml') {
  const file = new File([text], filename, { type: mime });
  if (navigator.canShare && navigator.canShare({ files: [file] })) {
    try { await navigator.share({ files: [file], title: filename }); return; } catch (e) { if (e.name === 'AbortError') return; }
  }
  const a = document.createElement('a');
  a.href = URL.createObjectURL(file); a.download = filename;
  document.body.appendChild(a); a.click(); a.remove();
  setTimeout(() => URL.revokeObjectURL(a.href), 5000);
}
const safeName = (s) => (s || 'ruta').replace(/[^\p{L}\p{N} _-]/gu, '').trim().replace(/\s+/g, '_').slice(0, 60) || 'ruta';

// ---------------- Almacén local (IndexedDB) ----------------
const DB = {
  _db: null,
  open() {
    if (this._db) return Promise.resolve(this._db);
    return new Promise((res, rej) => {
      const r = indexedDB.open('maprog', 1);
      r.onupgradeneeded = () => r.result.createObjectStore('trails', { keyPath: 'id' });
      r.onsuccess = () => { this._db = r.result; res(r.result); };
      r.onerror = () => rej(r.error);
    });
  },
  async _run(mode, fn) {
    const db = await this.open();
    return new Promise((res, rej) => {
      const tx = db.transaction('trails', mode); const req = fn(tx.objectStore('trails'));
      tx.oncomplete = () => res(req && req.result); tx.onerror = () => rej(tx.error);
    });
  },
  all() { return this._run('readonly', (s) => s.getAll()).then((l) => (l || []).sort((a, b) => b.createdAt - a.createdAt)); },
  get(id) { return this._run('readonly', (s) => s.get(id)); },
  put(t) { return this._run('readwrite', (s) => s.put(t)); },
  del(id) { return this._run('readwrite', (s) => s.delete(id)); },
};
if (navigator.storage && navigator.storage.persist) navigator.storage.persist().catch(() => {});

// ---------------- Mapas ----------------
const LAYERS = {
  osm: { name: 'OpenStreetMap', url: 'https://tile.openstreetmap.org/{z}/{x}/{y}.png', max: 19, attr: '© <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>' },
  topo: { name: 'Topográfico', url: 'https://{s}.tile.opentopomap.org/{z}/{x}/{y}.png', max: 17, attr: '© OpenStreetMap · © <a href="https://opentopomap.org">OpenTopoMap</a> (CC-BY-SA)' },
  ign: { name: '🧭 IGN Topográfico', url: 'https://www.ign.es/wmts/mapa-raster?service=WMTS&request=GetTile&version=1.0.0&layer=MTN&style=default&tilematrixset=GoogleMapsCompatible&format=image/jpeg&TileMatrix={z}&TileCol={x}&TileRow={y}', max: 17, attr: 'Mapa: CC BY 4.0 <a href="https://www.ign.es">ign.es</a>' },
  pnoa: { name: '📷 Aérea IGN (PNOA)', url: 'https://www.ign.es/wmts/pnoa-ma?request=GetTile&service=WMTS&VERSION=1.0.0&Layer=OI.OrthoimageCoverage&Style=default&Format=image/jpeg&TileMatrixSet=GoogleMapsCompatible&TileMatrix={z}&TileRow={y}&TileCol={x}', max: 19, attr: 'Ortofoto PNOA: CC BY 4.0 <a href="https://www.scne.es">scne.es</a>' },
};
function makeMap(el, opts = {}) {
  const m = L.map(el, { zoomControl: false, attributionControl: true, ...opts }).setView([40.2, -3.7], 6);
  m.attributionControl.setPrefix(false);
  const base = {}; let cur = localStorage.getItem('layer') || 'topo';
  if (!LAYERS[cur]) cur = 'topo';
  // Sin conexión, el mapa pasa solo al IGN (es el que se descarga para usar sin cobertura)
  if (!navigator.onLine) cur = 'ign';
  for (const [k, l] of Object.entries(LAYERS)) {
    base[l.name] = L.tileLayer(l.url, { maxZoom: l.max, maxNativeZoom: Math.min(l.max, 17), attribution: l.attr, subdomains: 'abc', crossOrigin: false });
    base[l.name]._key = k;
  }
  base[LAYERS[cur].name].addTo(m);
  L.control.layers(base, null, { position: 'topright' }).addTo(m);
  L.control.zoom({ position: 'topright', zoomInTitle: 'Acercar', zoomOutTitle: 'Alejar' }).addTo(m);
  L.control.scale({ position: 'topleft', imperial: false }).addTo(m);
  m.on('baselayerchange', (e) => localStorage.setItem('layer', e.layer._key));
  return m;
}
const posIcon = () => L.divIcon({ className: '', html: '<div class="pos"></div>', iconSize: [18, 18], iconAnchor: [9, 9] });
const emojiIcon = (e) => L.divIcon({ className: 'wpicon', html: e, iconSize: [24, 24], iconAnchor: [12, 20] });
const dotIcon = (c) => L.divIcon({ className: '', html: `<div style="width:14px;height:14px;border-radius:50%;background:${c};border:2px solid #fff;box-shadow:0 1px 3px rgba(0,0,0,.5)"></div>`, iconSize: [14, 14], iconAnchor: [7, 7] });

function drawTrack(map, pts, wpts, color = '#FF5722') {
  const g = L.featureGroup().addTo(map);
  if (pts.length) {
    L.polyline(pts.map((p) => [p.lat, p.lon]), { color: '#fff', weight: 8, opacity: 0.8 }).addTo(g);
    L.polyline(pts.map((p) => [p.lat, p.lon]), { color, weight: 5 }).addTo(g);
    L.marker([pts[0].lat, pts[0].lon], { icon: dotIcon('#2E7D32') }).addTo(g);
    const l = pts[pts.length - 1];
    L.marker([l.lat, l.lon], { icon: dotIcon('#D32F2F') }).addTo(g);
  }
  for (const w of wpts || []) {
    const mk = L.marker([w.lat, w.lon], { icon: emojiIcon(wptEmoji(w.type)) }).addTo(g);
    const img = w.photo || w.photoData;
    mk.bindPopup(`<b>${esc(w.name)}</b><br><span class="muted">${esc(wptLabel(w.type))}</span>${w.description ? `<br>${esc(w.description)}` : ''}${img ? `<br><img src="${esc(img)}" style="width:180px;border-radius:8px;margin-top:6px">` : ''}`);
  }
  return g;
}

// Teselas a lo largo del track para usar el mapa sin cobertura (pocas, solo las que pisa la ruta)
async function prefetchTiles(pts) {
  // Como en Android: mapa topográfico del IGN de una franja de 1,5 km a cada lado del trazado (zoom 11–16)
  if (!pts || !pts.length) return 0;
  const L0 = LAYERS.ign;
  const set = new Set();
  const step = Math.max(1, Math.floor(pts.length / 300));
  const R = 1500;
  for (let z = 11; z <= 16; z++) {
    const n = 2 ** z;
    for (let i = 0; i < pts.length; i += step) {
      const p = pts[i];
      const r = (p.lat * Math.PI) / 180;
      const tileM = (40075016 * Math.cos(r)) / n;
      const k = Math.max(0, Math.ceil(R / tileM));
      const x = Math.floor(((p.lon + 180) / 360) * n);
      const y = Math.floor(((1 - Math.log(Math.tan(r) + 1 / Math.cos(r)) / Math.PI) / 2) * n);
      for (let dx = -k; dx <= k; dx++) for (let dy = -k; dy <= k; dy++) set.add(`${z}/${x + dx}/${y + dy}`);
    }
    if (set.size > 6000) break; // rutas muy largas: algo menos de zoom
  }
  const urls = [...set].slice(0, 6000).map((t) => {
    const [z, x, y] = t.split('/');
    return L0.url.replace('{z}', z).replace('{x}', x).replace('{y}', y);
  });
  let ok = 0;
  for (let i = 0; i < urls.length; i += 8) {
    await Promise.all(urls.slice(i, i + 8).map((u) => fetch(u, { mode: 'no-cors' }).then(() => ok++).catch(() => {})));
  }
  return ok;
}

// ---------------- Sesión ----------------
const Auth = {
  user: null, profile: null,
  async init() {
    if (!sb) return;
    try {
      const { data } = await sb.auth.getSession();
      this.user = data.session?.user || null;
      if (this.user) await this.loadProfile();
    } catch (e) { console.warn(e); }
    sb.auth.onAuthStateChange(async (_ev, session) => {
      const was = this.user?.id; this.user = session?.user || null;
      if (this.user && this.user.id !== was) { await this.loadProfile(); Sync.run(); }
      if (!this.user) this.profile = null;
      if (state.tab === 'profile') renderProfile();
    });
  },
  async loadProfile() {
    const { data } = await sb.from('profiles').select('*').eq('id', this.user.id).maybeSingle();
    this.profile = data;
  },
  need(msg = 'Inicia sesión en Perfil') { if (!this.user) { toast(msg); return false; } return true; },
};

// ---------------- Subida de rutas (con cola de pendientes, como en Android) ----------------
async function dataUrlToBlob(u) { return (await fetch(u)).blob(); }
const Sync = {
  busy: false,
  async upload(t) {
    if (!sb || !Auth.user) throw new Error('Inicia sesión para subir rutas');
    const uid = Auth.user.id;
    const wpts = [];
    for (const w of t.waypoints || []) {
      let photo = w.photo || null;
      if (!photo && w.photoData) {
        const path = `${uid}/${Date.now()}_${Math.random().toString(36).slice(2, 8)}.jpg`;
        const { error } = await sb.storage.from('photos').upload(path, await dataUrlToBlob(w.photoData), { contentType: 'image/jpeg', upsert: true });
        if (error) throw error;
        photo = sb.storage.from('photos').getPublicUrl(path).data.publicUrl;
        w.photo = photo;
      }
      wpts.push({ lat: w.lat, lon: w.lon, ele: w.ele || 0, name: w.name, type: w.type || 'generic', description: w.description || '', photo });
    }
    let pts = TM.simplify(t.points, 5);
    while (pts.length > 5000) pts = pts.filter((_, i) => i % 2 === 0 || i === pts.length - 1);
    const s = TM.stats(t.points);
    const row = {
      user_id: uid, name: t.name.slice(0, 120), description: t.description || '', activity: t.activity, difficulty: t.difficulty,
      distance_m: s.distanceM, elev_gain_m: s.elevGainM, elev_loss_m: s.elevLossM, max_ele_m: s.maxEleM, min_ele_m: s.minEleM,
      moving_time_s: s.movingTimeS, total_time_s: s.totalTimeS, circular: s.circular,
      start_lat: t.points[0].lat, start_lon: t.points[0].lon, is_public: t.isPublic !== false,
      cover_url: wpts.find((w) => w.photo)?.photo || null,
      points: pts.map((p) => ({ lat: p.lat, lon: p.lon, ele: p.ele || 0, time: p.time || 0 })), waypoints: wpts,
    };
    const { data, error } = await sb.from('trails').insert(row).select('id').single();
    if (error) throw error;
    t.remoteId = data.id; t.pending = false;
    for (const w of t.waypoints || []) if (w.photo) delete w.photoData; // ya está en la nube
    await DB.put(t);
    return data.id;
  },
  async run() {
    if (this.busy || !Auth.user || !navigator.onLine) return;
    this.busy = true;
    try {
      const list = (await DB.all()).filter((t) => t.pending && !t.remoteId);
      for (const t of list) {
        try { await this.upload(t); toast(`☁️ «${t.name}» subida`); } catch (e) { console.warn('subida', e); break; }
      }
    } finally { this.busy = false; }
  },
};
addEventListener('online', () => Sync.run());

// ---------------- Navegación ----------------
const state = { tab: 'explore' };
function showTab(tab) {
  state.tab = tab;
  $$('.screen').forEach((s) => s.classList.toggle('on', s.id === `s-${tab}`));
  $$('nav.tabs button').forEach((b) => b.classList.toggle('on', b.dataset.tab === tab));
  if (tab === 'explore') Explore.onShow();
  if (tab === 'record') Rec.onShow();
  if (tab === 'profile') renderProfile();
}
$$('nav.tabs button').forEach((b) => b.addEventListener('click', () => showTab(b.dataset.tab)));

// Páginas que se apilan encima (ficha de ruta, perfil de otro usuario)
const pages = [];
function openPage(title) {
  const el = document.createElement('div');
  el.className = 'page';
  el.innerHTML = `<header><button class="back" aria-label="Volver">‹</button><div class="ttl">${esc(title)}</div><div class="hact"></div></header><div class="body"></div>`;
  document.body.appendChild(el);
  requestAnimationFrame(() => requestAnimationFrame(() => el.classList.add('on')));
  const p = { el, body: $('.body', el), head: $('.hact', el), onClose: [] };
  $('.back', el).onclick = () => closePage(p);
  pages.push(p);
  return p;
}
function closePage(p) {
  p.onClose.forEach((f) => f());
  p.el.classList.remove('on');
  setTimeout(() => p.el.remove(), 260);
  const i = pages.indexOf(p); if (i >= 0) pages.splice(i, 1);
}
function closeAllPages() { [...pages].forEach(closePage); }

function sheet(html) {
  const bg = document.createElement('div');
  bg.className = 'sheetbg';
  bg.innerHTML = `<div class="sheet">${html}</div>`;
  document.body.appendChild(bg);
  const close = () => bg.remove();
  bg.addEventListener('click', (e) => { if (e.target === bg) close(); });
  return { el: $('.sheet', bg), close };
}
function confirmSheet(msg, okText = 'Aceptar', danger = false) {
  return new Promise((res) => {
    const s = sheet(`<h2>${esc(msg)}</h2><div class="row" style="margin-top:14px"><button class="btn sec2" style="flex:1" data-no>Cancelar</button><button class="btn ${danger ? 'red' : ''}" style="flex:1" data-ok>${esc(okText)}</button></div>`);
    $('[data-no]', s.el).onclick = () => { s.close(); res(false); };
    $('[data-ok]', s.el).onclick = () => { s.close(); res(true); };
  });
}

// ---------------- EXPLORA ----------------
const Explore = {
  q: { text: '', activities: [], sort: 'popular', kinds: [], communities: [], provinces: [], near: null, radiusKm: 15,
    minKm: null, maxKm: null, maxDiff: null, maxGain: null, maxHours: null, circular: false, followed: false, bbox: null },
  view: 'list', map: null, markers: null, results: [], loaded: false, seq: 0,
  init() {
    const chips = $('#actChips');
    chips.innerHTML = `<button class="chip on" data-a="">Todas</button>` + ACTIVITIES.map((a) => `<button class="chip" data-a="${a[0]}">${a[2]} ${a[1]}</button>`).join('');
    // Se pueden marcar varias actividades a la vez; «Todas» las desmarca
    chips.addEventListener('click', (e) => {
      const b = e.target.closest('.chip'); if (!b) return;
      const a = b.dataset.a;
      if (!a) this.q.activities = [];
      else this.q.activities = this.q.activities.includes(a) ? this.q.activities.filter((x) => x !== a) : [...this.q.activities, a];
      $$('.chip', chips).forEach((c) => c.classList.toggle('on', c.dataset.a ? this.q.activities.includes(c.dataset.a) : !this.q.activities.length));
      this.search();
    });
    $('#sort').innerHTML = SORTS.map((s) => `<option value="${s[0]}">${s[1]}</option>`).join('');
    $('#sort').onchange = (e) => { this.q.sort = e.target.value; this.search(); };
    let deb;
    $('#q').addEventListener('input', (e) => { clearTimeout(deb); deb = setTimeout(() => { this.q.text = e.target.value; this.search(); }, 450); });
    $('#q').addEventListener('keydown', (e) => { if (e.key === 'Enter') { e.target.blur(); this.q.text = e.target.value; this.search(); } });
    $('#btnFilters').onclick = () => this.filters();
    $('#vList').onclick = () => this.setView('list');
    $('#vMap').onclick = () => this.setView('map');
    $('#btnArea').onclick = () => {
      const b = this.map.getBounds();
      this.q.bbox = [b.getSouth(), b.getWest(), b.getNorth(), b.getEast()];
      this.search(true);
    };
    $('#exLoc').onclick = () => locateOnce((p) => this.map.setView([p.lat, p.lon], 13));
    $('#results').addEventListener('click', (e) => { const c = e.target.closest('[data-id]'); if (c) openRemoteTrail(c.dataset.id); });
  },
  onShow() {
    if (!this.loaded) { this.loaded = true; this.search(); }
    if (this.map) setTimeout(() => this.map.invalidateSize(), 50);
  },
  setView(v) {
    this.view = v;
    $('#vList').classList.toggle('on', v === 'list'); $('#vMap').classList.toggle('on', v === 'map');
    $('#exList').classList.toggle('hidden', v !== 'list'); $('#exMapWrap').classList.toggle('hidden', v !== 'map');
    if (v === 'map') {
      if (!this.map) {
        this.map = makeMap('exMap');
        this.markers = L.featureGroup().addTo(this.map);
      }
      setTimeout(() => { this.map.invalidateSize(); this.drawMarkers(true); }, 50);
    } else if (this.q.bbox) { this.q.bbox = null; this.search(); }
  },
  activeFilters() {
    const q = this.q; let n = 0;
    for (const k of ['near', 'minKm', 'maxKm', 'maxDiff', 'maxGain', 'maxHours']) if (q[k] != null) n++;
    n += q.kinds.length + q.communities.length + q.provinces.length;
    if (q.circular) n++; if (q.followed) n++;
    return n;
  },
  async search(keepView = false) {
    const my = ++this.seq;
    const box = $('#results');
    if (!sb) { box.innerHTML = '<div class="empty">No se ha podido cargar la conexión con Maprog.</div>'; return; }
    if (!navigator.onLine) { box.innerHTML = '<div class="empty">📴 Sin conexión.<br>Tus rutas guardadas están en Perfil.</div>'; return; }
    box.innerHTML = '<div class="empty">Buscando…</div>';
    $('#count').textContent = '';
    const q = this.q;
    try {
      let followed = null;
      if (q.followed) {
        if (!Auth.user) { box.innerHTML = '<div class="empty">Inicia sesión para ver rutas de autores que sigues.</div>'; return; }
        const { data } = await sb.from('follows').select('followee_id').eq('follower_id', Auth.user.id);
        followed = (data || []).map((r) => r.followee_id);
        if (!followed.length) { box.innerHTML = '<div class="empty">Aún no sigues a nadie.</div>'; this.results = []; this.drawMarkers(); return; }
      }
      let r = sb.from('trail_feed').select(FEED_COLS);
      const t = q.text.trim().replace(/[,()*%\\]/g, ' ').trim();
      if (t) r = r.or(`name.ilike.*${t}*,ref.ilike.*${t}*,town.ilike.*${t}*,province.ilike.*${t}*`);
      if (q.activities.length) r = r.in('activity', q.activities);
      if (q.minKm != null) r = r.gte('distance_m', q.minKm * 1000);
      if (q.maxKm != null) r = r.lte('distance_m', q.maxKm * 1000);
      if (q.maxDiff != null) r = r.lte('difficulty', q.maxDiff);
      if (q.maxGain != null) r = r.lte('elev_gain_m', q.maxGain);
      if (q.maxHours != null) r = r.lte('total_time_s', q.maxHours * 3600);
      if (q.circular) r = r.eq('circular', true);
      // trail_kind: GR, PR, SL o USUARIO (se pueden elegir varios)
      if (q.kinds.length) r = r.in('trail_kind', q.kinds);
      // Zona: provincias elegidas + todas las de las comunidades en las que no se ha elegido ninguna provincia
      if (q.provinces.length) {
        const todas = [...q.provinces, ...q.communities.filter((c) => !SPAIN[c].some((p) => q.provinces.includes(p))).flatMap((c) => SPAIN[c])];
        r = r.in('province', todas);
      } else if (q.communities.length) r = r.in('community', q.communities);
      if (q.near) {
        const dLat = q.radiusKm / 111, dLon = q.radiusKm / (111 * Math.cos((q.near.lat * Math.PI) / 180));
        r = r.gte('start_lat', q.near.lat - dLat).lte('start_lat', q.near.lat + dLat).gte('start_lon', q.near.lon - dLon).lte('start_lon', q.near.lon + dLon);
      }
      if (followed) r = r.in('user_id', followed);
      if (q.bbox) r = r.gte('start_lat', q.bbox[0]).lte('start_lat', q.bbox[2]).gte('start_lon', q.bbox[1]).lte('start_lon', q.bbox[3]);
      const ord = { popular: ['claps_count', false], rank: ['trail_rank', false], recent: ['created_at', false], short: ['distance_m', true], long: ['distance_m', false], easy: ['difficulty', true] }[q.sort];
      r = r.order(ord[0], { ascending: ord[1] }).limit(q.bbox ? 150 : 60);
      const { data, error } = await r;
      if (my !== this.seq) return;
      if (error) throw error;
      let list = data || [];
      if (q.near) {
        const dk = (x) => TM.dist(q.near.lat, q.near.lon, x.start_lat, x.start_lon) / 1000;
        list = list.filter((x) => dk(x) <= q.radiusKm);
        if (q.sort === 'popular') list.sort((a, b) => dk(a) - dk(b));
      }
      this.results = list;
      this.render();
      this.drawMarkers(!keepView);
    } catch (e) {
      if (my !== this.seq) return;
      console.warn(e);
      box.innerHTML = `<div class="empty">No se han podido cargar las rutas.<br><small>${esc(e.message || e)}</small></div>`;
    }
  },
  render() {
    const n = this.activeFilters();
    $('#btnFilters').textContent = n ? `⚙️${n}` : '⚙️';
    $('#count').textContent = `${this.results.length} rutas`;
    $('#results').innerHTML = this.results.length ? this.results.map(trailCard).join('') : '<div class="empty">No hay rutas con estos filtros.</div>';
  },
  drawMarkers(fit) {
    if (!this.map) return;
    this.markers.clearLayers();
    for (const t of this.results) {
      if (!t.start_lat && !t.start_lon) continue;
      const color = t.source !== 'user' ? ({ GR: '#C62828', PR: '#F9A825', SL: '#2E7D32' }[t.trail_type] || '#6D4C41') : '#1565C0';
      const m = L.circleMarker([t.start_lat, t.start_lon], { radius: 8, color: '#fff', weight: 2, fillColor: color, fillOpacity: 1 }).addTo(this.markers);
      m.bindPopup(`<b>${esc(t.name)}</b><br>${act(t.activity)[2]} ${Fmt.km(t.distance_m)} · ⬆ ${Fmt.m(t.elev_gain_m)}<br><a href="#" data-open="${t.id}">Ver ruta ›</a>`);
    }
    if (fit && this.markers.getLayers().length) this.map.fitBounds(this.markers.getBounds().pad(0.1), { maxZoom: 13 });
  },
  filters() {
    const q = this.q;
    const opt = (v, l, cur) => `<option value="${esc(v)}" ${cur === v ? 'selected' : ''}>${esc(l)}</option>`;
    const mchip = (v, l, arr) => `<button type="button" class="chip ${arr.includes(v) ? 'on' : ''}" data-v="${esc(v)}">${esc(l)}</button>`;
    const picked = (id) => $$(`${id} .chip.on`, s.el).map((c) => c.dataset.v);
    const s = sheet(`
      <h2>Filtros</h2>
      <label class="f">Tipo de ruta <span class="muted">(puedes marcar varios)</span></label>
      <div class="chips wrapc" id="fKinds">${[['GR', '🪧 GR · Gran Recorrido'], ['PR', '🪧 PR · Pequeño Recorrido'], ['SL', '🪧 SL · Sendero Local'], ['USUARIO', '👥 De usuarios']].map((k) => mchip(k[0], k[1], q.kinds)).join('')}</div>
      <label class="f">Cerca de (pueblo o ciudad)</label>
      <input class="inp" id="fNear" placeholder="Escribe un pueblo…" value="${esc(q.near?.name || '')}" autocomplete="off">
      <div id="fSugg"></div>
      <div class="row" style="margin-top:6px"><span class="muted">Radio</span><input type="range" id="fRad" min="2" max="50" value="${q.radiusKm}" style="flex:1"><b id="fRadV">${q.radiusKm} km</b></div>
      <label class="f">Comunidad autónoma <span class="muted">(varias)</span></label>
      <div class="chips wrapc" id="fCom">${Object.keys(SPAIN).map((c) => mchip(c, c, q.communities)).join('')}</div>
      <label class="f">Provincia <span class="muted">(varias)</span></label>
      <div class="chips wrapc" id="fProv"></div>
      <label class="f">Distancia (km)</label>
      <div class="row"><input class="inp" id="fMin" type="number" inputmode="numeric" placeholder="Mín." value="${q.minKm ?? ''}"><input class="inp" id="fMax" type="number" inputmode="numeric" placeholder="Máx." value="${q.maxKm ?? ''}"></div>
      <label class="f">Desnivel positivo máximo (m)</label>
      <input class="inp" id="fGain" type="number" inputmode="numeric" placeholder="Sin límite" value="${q.maxGain ?? ''}">
      <label class="f">Duración máxima (horas)</label>
      <input class="inp" id="fHours" type="number" inputmode="numeric" placeholder="Sin límite" value="${q.maxHours ?? ''}">
      <label class="f">Dificultad máxima</label>
      <select class="inp" id="fDiff">${opt('', 'Cualquiera', q.maxDiff == null ? '' : String(q.maxDiff))}${DIFF.map((d, i) => opt(String(i + 1), d, String(q.maxDiff))).join('')}</select>
      <label class="row" style="margin-top:12px"><input type="checkbox" id="fCirc" ${q.circular ? 'checked' : ''}> Solo circulares</label>
      <label class="row" style="margin-top:8px"><input type="checkbox" id="fFol" ${q.followed ? 'checked' : ''}> Solo autores que sigo</label>
      <div class="row" style="margin-top:16px"><button class="btn sec2" style="flex:1" id="fReset">Borrar</button><button class="btn" style="flex:2" id="fApply">Ver rutas</button></div>`);
    const el = s.el;
    ['#fKinds', '#fCom', '#fProv'].forEach((id) => $(id, el).addEventListener('click', (e) => {
      const c = e.target.closest('.chip'); if (!c) return;
      c.classList.toggle('on');
      if (id === '#fCom') fillProv();
    }));
    const fillProv = () => {
      const coms = picked('#fCom');
      const ya = $('#fProv', el).children.length ? picked('#fProv') : q.provinces;
      const provs = (coms.length ? coms.flatMap((c) => SPAIN[c]) : Object.values(SPAIN).flat()).sort((a, b) => a.localeCompare(b, 'es'));
      $('#fProv', el).innerHTML = provs.map((p) => mchip(p, p, ya)).join('');
    };
    fillProv();
    $('#fRad', el).oninput = (e) => { $('#fRadV', el).textContent = `${e.target.value} km`; };
    let near = q.near, deb;
    $('#fNear', el).oninput = (e) => {
      near = null; clearTimeout(deb);
      const t = e.target.value.trim();
      if (t.length < 2) { $('#fSugg', el).innerHTML = ''; return; }
      deb = setTimeout(async () => {
        const { data } = await sb.from('places').select('id,name,lat,lon,province').ilike('name', `%${t}%`).order('kind').limit(15);
        $('#fSugg', el).innerHTML = data && data.length ? `<div class="sugg">${data.map((p, i) => `<div data-i="${i}">${esc(p.name)} <span class="muted">${esc(p.province || '')}</span></div>`).join('')}</div>` : '';
        $$('#fSugg [data-i]', el).forEach((d) => { d.onclick = () => { near = data[+d.dataset.i]; $('#fNear', el).value = near.name; $('#fSugg', el).innerHTML = ''; }; });
      }, 300);
    };
    const num = (id) => { const v = $(id, el).value.trim(); return v === '' ? null : Number(v); };
    $('#fReset', el).onclick = () => {
      Object.assign(q, { kinds: [], communities: [], provinces: [], near: null, minKm: null, maxKm: null, maxDiff: null, maxGain: null, maxHours: null, circular: false, followed: false });
      s.close(); this.search();
    };
    $('#fApply', el).onclick = () => {
      Object.assign(q, {
        kinds: picked('#fKinds'), communities: picked('#fCom'), provinces: picked('#fProv'),
        near: $('#fNear', el).value.trim() ? near : null, radiusKm: +$('#fRad', el).value,
        minKm: num('#fMin'), maxKm: num('#fMax'), maxGain: num('#fGain'), maxHours: num('#fHours'), maxDiff: num('#fDiff'),
        circular: $('#fCirc', el).checked, followed: $('#fFol', el).checked,
      });
      s.close(); this.search();
    };
  },
};
document.addEventListener('click', (e) => {
  const a = e.target.closest('[data-open]');
  if (a) { e.preventDefault(); openRemoteTrail(a.dataset.open); }
});

function trailCard(t) {
  const a = act(t.activity);
  const official = t.source && t.source !== 'user';
  const sub = official
    ? `<span class="badge ${esc(t.trail_type || '')}">🪧 ${esc(t.ref || t.trail_type || 'Homologado')}</span>${esc([t.town, t.province].filter(Boolean).join(', '))}`
    : `por <b>${esc(t.username || '¿?')}</b>${t.province ? ` · ${esc(t.province)}` : ''}`;
  const cover = t.cover_url ? `<img class="cov" loading="lazy" src="${esc(t.cover_url)}" alt="">` : `<div class="em">${a[2]}</div>`;
  return `<div class="card trail" data-id="${esc(t.id)}">${cover}<div style="flex:1;min-width:0">
    <div class="t">${esc(t.name)}</div><div class="s">${sub}</div>
    <div class="m"><span>📏 ${Fmt.km(t.distance_m)}</span><span>⬆ ${Fmt.m(t.elev_gain_m)}</span>${t.total_time_s ? `<span>⏱ ${Fmt.hm(t.total_time_s)}</span>` : ''}<span>${diffLabel(t.difficulty)}</span>${t.circular ? '<span>🔁</span>' : ''}${t.claps_count ? `<span>👏 ${t.claps_count}</span>` : ''}${t.comments_count ? `<span>💬 ${t.comments_count}</span>` : ''}</div>
  </div><div class="rank"><b>${t.trail_rank ?? '–'}</b>Puntuación</div></div>`;
}

// ---------------- FICHA DE RUTA ----------------
async function openRemoteTrail(id) {
  const p = openPage('Cargando…');
  p.body.innerHTML = '<div class="empty">Cargando ruta…</div>';
  try {
    const [{ data: t, error: e1 }, { data: g, error: e2 }] = await Promise.all([
      sb.from('trail_feed').select(FEED_COLS).eq('id', id).maybeSingle(),
      sb.from('trails').select('id,points,waypoints').eq('id', id).maybeSingle(),
    ]);
    if (e1 || e2) throw e1 || e2;
    if (!t) throw new Error('La ruta no existe o es privada');
    renderTrail(p, {
      remote: t, name: t.name, description: t.description, activity: t.activity, difficulty: t.difficulty,
      points: (g?.points || []).map((x) => ({ lat: x.lat, lon: x.lon, ele: x.ele || 0, time: x.time || 0 })), waypoints: g?.waypoints || [],
    });
  } catch (e) {
    // Sin conexión: si está guardada en el móvil, se abre desde ahí
    const local = (await DB.all()).find((x) => x.remoteId === id);
    if (local) { closePage(p); openLocalTrail(local.id); return; }
    p.body.innerHTML = `<div class="empty">No se ha podido abrir la ruta.<br><small>${esc(e.message || e)}</small></div>`;
  }
}
async function openLocalTrail(id) {
  const t = await DB.get(id);
  if (!t) return toast('Ruta no encontrada');
  const p = openPage(t.name);
  renderTrail(p, { local: t, remote: t.meta || null, name: t.name, description: t.description, activity: t.activity, difficulty: t.difficulty, points: t.points, waypoints: t.waypoints });
}

function renderTrail(p, T) {
  $('.ttl', p.el).textContent = T.name;
  const r = T.remote, L0 = T.local;
  const s = TM.stats(T.points);
  const st = r ? { distanceM: r.distance_m, elevGainM: r.elev_gain_m, elevLossM: r.elev_loss_m, maxEleM: r.max_ele_m, minEleM: r.min_ele_m, totalTimeS: r.total_time_s, movingTimeS: r.moving_time_s, circular: r.circular } : s;
  const official = r && r.source && r.source !== 'user';
  const mine = r && Auth.user && r.user_id === Auth.user.id;
  const remoteId = r?.id || L0?.remoteId || null;
  const a = act(T.activity);
  const cover = r?.cover_url ? `<div class="dcover"><img src="${esc(r.cover_url)}" alt=""><div class="dcap"><b>${esc(T.name)}</b></div></div>${r.cover_attribution ? `<div class="credit">${r.cover_page ? `<a href="${esc(r.cover_page)}" target="_blank" rel="noopener">${esc(r.cover_attribution)}</a>` : esc(r.cover_attribution)}</div>` : ''}` : '';
  p.body.innerHTML = `${cover}
    <div class="dmap"><div class="map" id="dm" style="position:absolute;inset:0"></div></div>
    <div class="sec">
      <div class="muted">${a[2]} ${esc(a[1])}${official ? ` · <span class="badge ${esc(r.trail_type || '')}">🪧 ${esc(r.ref || r.trail_type || 'Homologado')}</span>` : ''}${r?.created_at && !official ? ` · ${Fmt.date(r.created_at)}` : ''}</div>
      ${r && !official ? `<div class="row" style="margin-top:8px"><div class="av" style="width:36px;height:36px;font-size:16px">${esc((r.username || '?')[0].toUpperCase())}</div><a href="#" id="author" style="font-weight:600">${esc(r.username || '')}</a>${!mine && r.user_id ? '<button class="btn sec2" id="follow" style="margin-left:auto;padding:6px 12px">Seguir</button>' : ''}</div>` : ''}
      ${L0 && !r ? `<div class="muted" style="margin-top:4px">${L0.remoteId ? '☁️ Subida a Maprog' : L0.pending ? '⏳ Pendiente de subir' : '📱 Solo en este iPhone'} · ${Fmt.date(L0.createdAt)}</div>` : ''}
    </div>
    <div class="sec" style="padding-top:0"><div class="stats">
      <div class="stat"><b>${Fmt.km(st.distanceM)}</b><span>Distancia</span></div>
      <div class="stat"><b>${Fmt.m(st.elevGainM)}</b><span>Desnivel +</span></div>
      <div class="stat"><b>${Fmt.m(st.elevLossM)}</b><span>Desnivel −</span></div>
      <div class="stat"><b>${Fmt.m(st.maxEleM)}</b><span>Alt. máxima</span></div>
      <div class="stat"><b>${Fmt.m(st.minEleM)}</b><span>Alt. mínima</span></div>
      <div class="stat"><b>${st.totalTimeS ? Fmt.hm(st.totalTimeS) : '–'}</b><span>Tiempo</span></div>
      <div class="stat"><b>${diffLabel(T.difficulty)}</b><span>Dificultad</span></div>
      <div class="stat"><b>${st.circular ? 'Sí' : 'No'}</b><span>Circular</span></div>
      <div class="stat"><b>${r?.trail_rank ?? '–'}</b><span>Puntuación</span></div>
    </div></div>
    <div class="sec acts">
      <button class="btn o" id="bFollow">🧭 Seguir ruta</button>
      ${remoteId ? `<button class="btn sec2" id="bClap">👏 <span id="clapN">${r?.claps_count ?? ''}</span></button>` : ''}
      <button class="btn sec2" id="bGpx">⬇️ GPX</button>
      ${!L0 ? '<button class="btn sec2" id="bSave">💾 Guardar en el iPhone</button>' : ''}
      ${L0 && !L0.remoteId && L0.origin !== 'saved' ? '<button class="btn" id="bUp">☁️ Subir a Maprog</button>' : ''}
      ${L0 ? '<button class="btn red" id="bDelL">🗑️ Borrar del iPhone</button>' : ''}
      ${mine ? '<button class="btn red" id="bDelR">🗑️ Borrar de Maprog</button>' : ''}
    </div>
    ${T.points.length > 1 ? '<div class="sec"><h3>Perfil de elevación</h3><canvas class="elev" id="elev"></canvas><div class="muted" id="elevInfo">Desliza el dedo por el perfil</div></div>' : ''}
    ${T.description ? `<div class="sec"><h3>Descripción</h3><div style="white-space:pre-wrap">${esc(T.description)}</div></div>` : ''}
    ${official ? `<div class="sec"><div class="tip">Dificultad y tiempo son estimaciones. Comprueba siempre la señalización y la información oficial del sendero.${r.operator ? `<br>Gestiona: ${esc(r.operator)}` : ''}${r.source_url ? `<br><a href="${esc(r.source_url)}" target="_blank" rel="noopener">Ver información oficial</a>` : ''}<br><small>${esc(r.attribution || 'Senderos © FEDME, del Centro de Descargas del CNIG (IGN), CC BY 4.0')}</small></div></div>` : ''}
    ${T.waypoints.length ? `<div class="sec"><h3>Waypoints (${T.waypoints.length})</h3>${T.waypoints.map((w, i) => `<div class="wpitem" data-w="${i}">${w.photo || w.photoData ? `<img src="${esc(w.photo || w.photoData)}" loading="lazy">` : `<span style="font-size:26px">${wptEmoji(w.type)}</span>`}<div><b>${esc(w.name)}</b><div class="muted">${esc(wptLabel(w.type))}${w.ele ? ` · ${Fmt.m(w.ele)}` : ''}</div>${w.description ? `<div style="font-size:13px">${esc(w.description)}</div>` : ''}</div></div>`).join('')}</div>` : ''}
    ${remoteId ? '<div class="sec"><h3>Comentarios</h3><div id="cms" class="muted">Cargando…</div><div class="row" style="margin-top:8px"><input class="inp" id="cmTxt" placeholder="Escribe un comentario" maxlength="1000"><button class="btn" id="cmSend">Enviar</button></div></div>' : ''}
  `;
  // Mapa
  const map = makeMap($('#dm', p.body), { dragging: true, tap: true });
  const g = drawTrack(map, T.points, T.waypoints);
  setTimeout(() => { map.invalidateSize(); if (g.getLayers().length) map.fitBounds(g.getBounds().pad(0.08)); else if (r) map.setView([r.start_lat, r.start_lon], 13); }, 300);
  const cursor = L.circleMarker([0, 0], { radius: 7, color: '#fff', weight: 2, fillColor: '#1E88E5', fillOpacity: 1 });
  $$('.wpitem', p.body).forEach((d) => { d.onclick = () => { const w = T.waypoints[+d.dataset.w]; map.setView([w.lat, w.lon], 16); p.body.scrollTo({ top: 0, behavior: 'smooth' }); }; });
  if ($('#elev', p.body)) drawElevation($('#elev', p.body), T.points, (i) => {
    if (i == null) { cursor.remove(); return; }
    const pt = T.points[i]; cursor.setLatLng([pt.lat, pt.lon]).addTo(map);
  }, $('#elevInfo', p.body));

  // Acciones
  $('#bFollow', p.body).onclick = () => {
    if (!T.points.length) return toast('Esta ruta no tiene track');
    Rec.setFollow({ name: T.name, points: T.points, waypoints: T.waypoints });
    if (navigator.onLine) prefetchTiles(T.points).then((n) => n && toast(`🗺️ Mapa de la zona descargado (${n} teselas)`));
    closeAllPages(); showTab('record');
  };
  $('#bGpx', p.body).onclick = () => shareFile(`${safeName(T.name)}.gpx`, Gpx.write(T.name, T.description, T.activity, T.points, T.waypoints));
  if ($('#bSave', p.body)) $('#bSave', p.body).onclick = async (e) => {
    e.target.disabled = true;
    await DB.put({ id: `s_${remoteId || Date.now()}`, origin: 'saved', remoteId, meta: r, name: T.name, description: T.description, activity: T.activity, difficulty: T.difficulty, isPublic: true, points: T.points, waypoints: T.waypoints, createdAt: Date.now(), pending: false });
    toast('💾 Guardada. Descargando el mapa del IGN de la zona…');
    const n = await prefetchTiles(T.points);
    toast(`✅ Ruta y mapa (${n} teselas) listos sin conexión`);
    e.target.textContent = '✅ Guardada';
  };
  if ($('#bUp', p.body)) $('#bUp', p.body).onclick = async (e) => {
    if (!Auth.need('Inicia sesión en Perfil para subir rutas')) return;
    e.target.disabled = true; e.target.textContent = 'Subiendo…';
    try { await Sync.upload(L0); toast('☁️ Ruta publicada'); e.target.textContent = '✅ Subida'; } catch (err) { toast(`Error: ${err.message || err}`); e.target.disabled = false; e.target.textContent = '☁️ Subir a Maprog'; }
  };
  if ($('#bDelL', p.body)) $('#bDelL', p.body).onclick = async () => {
    if (!(await confirmSheet('¿Borrar esta ruta del iPhone?', 'Borrar', true))) return;
    await DB.del(L0.id); toast('Borrada'); closePage(p); if (state.tab === 'profile') renderProfile();
  };
  if ($('#bDelR', p.body)) $('#bDelR', p.body).onclick = async () => {
    if (!(await confirmSheet('¿Borrar la ruta de Maprog para todos?', 'Borrar', true))) return;
    const { error } = await sb.from('trails').delete().eq('id', r.id);
    if (error) return toast(`Error: ${error.message}`);
    toast('Ruta borrada'); closePage(p); Explore.search();
  };
  if ($('#author', p.body)) $('#author', p.body).onclick = (e) => { e.preventDefault(); openUser(r.user_id, r.username); };
  const fb = $('#follow', p.body);
  if (fb) setupFollowBtn(fb, r.user_id);
  if (remoteId && sb) {
    const clapBtn = $('#bClap', p.body);
    let clapped = false, n = r?.claps_count || 0;
    const paint = () => { clapBtn.innerHTML = `👏 ${n}`; clapBtn.className = clapped ? 'btn' : 'btn sec2'; };
    paint();
    if (Auth.user) sb.from('claps').select('trail_id').eq('trail_id', remoteId).eq('user_id', Auth.user.id).then(({ data }) => { clapped = !!(data && data.length); paint(); });
    clapBtn.onclick = async () => {
      if (!Auth.need('Inicia sesión para aplaudir')) return;
      clapBtn.disabled = true;
      const q = clapped ? sb.from('claps').delete().eq('trail_id', remoteId).eq('user_id', Auth.user.id) : sb.from('claps').insert({ trail_id: remoteId, user_id: Auth.user.id });
      const { error } = await q;
      clapBtn.disabled = false;
      if (error) return toast(error.message);
      clapped = !clapped; n += clapped ? 1 : -1; paint();
    };
    const loadCm = async () => {
      const { data, error } = await sb.from('comment_feed').select('*').eq('trail_id', remoteId).order('created_at');
      const box = $('#cms', p.body); if (!box) return;
      if (error) { box.textContent = 'Sin conexión'; return; }
      box.className = '';
      box.innerHTML = data.length ? data.map((c) => `<div class="cm"><b>${esc(c.username)}</b><small>${Fmt.date(c.created_at)}</small><div>${esc(c.text)}</div></div>`).join('') : '<div class="muted">Sé el primero en comentar.</div>';
    };
    loadCm();
    $('#cmSend', p.body).onclick = async () => {
      const txt = $('#cmTxt', p.body).value.trim(); if (!txt) return;
      if (!Auth.need('Inicia sesión para comentar')) return;
      const { error } = await sb.from('comments').insert({ trail_id: remoteId, user_id: Auth.user.id, text: txt });
      if (error) return toast(error.message);
      $('#cmTxt', p.body).value = ''; loadCm();
    };
  }
  p.onClose.push(() => map.remove());
}

async function setupFollowBtn(btn, uid) {
  let on = false;
  const paint = () => { btn.textContent = on ? 'Siguiendo' : 'Seguir'; btn.className = on ? 'btn' : 'btn sec2'; btn.style.marginLeft = 'auto'; btn.style.padding = '6px 12px'; };
  if (Auth.user) { const { data } = await sb.from('follows').select('followee_id').eq('follower_id', Auth.user.id).eq('followee_id', uid); on = !!(data && data.length); }
  paint();
  btn.onclick = async () => {
    if (!Auth.need('Inicia sesión para seguir a otros')) return;
    const q = on ? sb.from('follows').delete().eq('follower_id', Auth.user.id).eq('followee_id', uid) : sb.from('follows').insert({ follower_id: Auth.user.id, followee_id: uid });
    const { error } = await q; if (error) return toast(error.message);
    on = !on; paint();
  };
}

async function openUser(uid, username) {
  const p = openPage(username || 'Usuario');
  p.body.innerHTML = '<div class="empty">Cargando…</div>';
  const [{ data: prof }, { data: trails }, fol, fwr] = await Promise.all([
    sb.from('profiles').select('*').eq('id', uid).maybeSingle(),
    sb.from('trail_feed').select(FEED_COLS).eq('user_id', uid).order('created_at', { ascending: false }).limit(100),
    sb.from('follows').select('followee_id', { count: 'exact', head: true }).eq('follower_id', uid),
    sb.from('follows').select('follower_id', { count: 'exact', head: true }).eq('followee_id', uid),
  ]);
  const me = Auth.user && Auth.user.id === uid;
  p.body.innerHTML = `<div class="sec"><div class="row"><div class="av">${esc((prof?.username || '?')[0].toUpperCase())}</div><div><b style="font-size:18px">${esc(prof?.username || username)}</b><div class="muted">${trails?.length || 0} rutas · ${fwr.count ?? 0} seguidores · ${fol.count ?? 0} siguiendo</div></div>${me ? '' : '<button class="btn sec2" id="fol">Seguir</button>'}</div>${prof?.bio ? `<p>${esc(prof.bio)}</p>` : ''}</div>
    <div class="list">${(trails || []).map(trailCard).join('') || '<div class="empty">Sin rutas públicas</div>'}</div>`;
  if (!me) setupFollowBtn($('#fol', p.body), uid);
  $$('[data-id]', p.body).forEach((c) => { c.onclick = () => openRemoteTrail(c.dataset.id); });
}

// Perfil de elevación en canvas, con cursor al deslizar el dedo
function drawElevation(cv, pts, onPick, info) {
  const cum = TM.cumulative(pts);
  const total = cum[cum.length - 1] || 1;
  const eles = pts.map((p) => p.ele || 0);
  let mn = Math.min(...eles), mx = Math.max(...eles);
  if (mx - mn < 20) { mx += 10; mn -= 10; }
  const draw = (sel) => {
    const dpr = devicePixelRatio || 1, W = cv.clientWidth, H = cv.clientHeight;
    cv.width = W * dpr; cv.height = H * dpr;
    const c = cv.getContext('2d'); c.scale(dpr, dpr);
    const padL = 38, padB = 16, padT = 8, w = W - padL - 6, h = H - padB - padT;
    const X = (d) => padL + (d / total) * w, Y = (e) => padT + h - ((e - mn) / (mx - mn)) * h;
    const dark = matchMedia('(prefers-color-scheme: dark)').matches;
    c.fillStyle = dark ? '#94A39A' : '#64706A'; c.font = '10px -apple-system,sans-serif';
    c.fillText(`${Math.round(mx)} m`, 2, padT + 8); c.fillText(`${Math.round(mn)} m`, 2, padT + h);
    c.fillText('0', padL, H - 3); const tl = Fmt.km(total); c.fillText(tl, W - 6 - c.measureText(tl).width, H - 3);
    c.beginPath(); c.moveTo(X(0), padT + h);
    pts.forEach((p, i) => c.lineTo(X(cum[i]), Y(eles[i])));
    c.lineTo(X(total), padT + h); c.closePath();
    const gr = c.createLinearGradient(0, padT, 0, padT + h); gr.addColorStop(0, 'rgba(46,125,50,.55)'); gr.addColorStop(1, 'rgba(46,125,50,.08)');
    c.fillStyle = gr; c.fill();
    c.beginPath(); pts.forEach((p, i) => (i ? c.lineTo(X(cum[i]), Y(eles[i])) : c.moveTo(X(cum[i]), Y(eles[i]))));
    c.strokeStyle = '#2E7D32'; c.lineWidth = 1.6; c.stroke();
    if (sel != null) {
      c.strokeStyle = '#1E88E5'; c.lineWidth = 1; c.beginPath(); c.moveTo(X(cum[sel]), padT); c.lineTo(X(cum[sel]), padT + h); c.stroke();
      c.fillStyle = '#1E88E5'; c.beginPath(); c.arc(X(cum[sel]), Y(eles[sel]), 4, 0, 7); c.fill();
    }
    return { padL, w };
  };
  let geo = draw(null);
  const pick = (ev) => {
    const t = ev.touches ? ev.touches[0] : ev;
    const rect = cv.getBoundingClientRect();
    const d = Math.max(0, Math.min(1, (t.clientX - rect.left - geo.padL) / geo.w)) * total;
    let i = cum.findIndex((x) => x >= d); if (i < 0) i = cum.length - 1;
    geo = draw(i); onPick(i);
    if (info) info.textContent = `${Fmt.km(cum[i])} · ${Fmt.m(eles[i])}`;
  };
  cv.addEventListener('touchstart', (e) => { e.preventDefault(); pick(e); }, { passive: false });
  cv.addEventListener('touchmove', (e) => { e.preventDefault(); pick(e); }, { passive: false });
  cv.addEventListener('mousemove', pick);
  addEventListener('resize', () => { geo = draw(null); });
}

// ---------------- GRABAR / SEGUIR RUTA ----------------
function locateOnce(cb) {
  if (!navigator.geolocation) return toast('Este navegador no tiene GPS');
  navigator.geolocation.getCurrentPosition((p) => cb({ lat: p.coords.latitude, lon: p.coords.longitude }), (e) => toast(geoErr(e)), { enableHighAccuracy: true, timeout: 15000 });
}
function geoErr(e) {
  if (e.code === 1) return 'Permiso de ubicación denegado. Actívalo en Ajustes › Privacidad › Localización › Safari (o Maprog).';
  if (e.code === 3) return 'El GPS tarda en responder… sal a cielo abierto.';
  return 'No se puede obtener la ubicación';
}

const REC_KEY = 'maprog-recording';
const Rec = {
  map: null, line: null, posMk: null, accC: null, followLayer: null, wptLayer: null,
  watchId: null, wake: null, audio: null, centered: false, autoCenter: true,
  // estado persistente
  s: { status: 'idle', points: [], waypoints: [], startedAt: 0, pausedMs: 0, pausedAt: 0 },
  follow: null, followIdx: 0, offRoute: false, nearWpts: new Set(),
  last: null,
  init() {
    try { const saved = JSON.parse(localStorage.getItem(REC_KEY) || 'null'); if (saved && saved.status !== 'idle') this.s = saved; } catch {}
    try { const f = JSON.parse(localStorage.getItem('maprog-follow') || 'null'); if (f) this.follow = f; } catch {}
    $('#recLoc').onclick = () => { this.autoCenter = true; if (this.last) this.map.setView([this.last.lat, this.last.lon], Math.max(this.map.getZoom(), 15)); else this.startWatch(); };
    $('#followClose').onclick = async () => { if (await confirmSheet('¿Dejar de seguir esta ruta?', 'Dejar de seguir')) this.setFollow(null); };
    setInterval(() => this.tick(), 1000);
    document.addEventListener('visibilitychange', () => {
      if (document.visibilityState === 'visible' && this.s.status === 'recording') this.lockScreen();
    });
    if (this.s.status !== 'idle') { toast('Grabación recuperada'); }
  },
  save() { try { localStorage.setItem(REC_KEY, JSON.stringify(this.s)); } catch (e) { console.warn(e); } },
  ensureMap() {
    if (this.map) return;
    this.map = makeMap('recMap');
    this.map.on('dragstart', () => { this.autoCenter = false; });
    this.followLayer = L.featureGroup().addTo(this.map);
    this.line = L.polyline([], { color: '#D32F2F', weight: 5 }).addTo(this.map);
    this.wptLayer = L.featureGroup().addTo(this.map);
    this.redraw();
  },
  onShow() {
    this.ensureMap();
    setTimeout(() => this.map.invalidateSize(), 50);
    this.renderCtl();
    this.drawFollow();
    if (this.s.points.length) this.map.setView([this.s.points.at(-1).lat, this.s.points.at(-1).lon], 16);
    else if (!this.follow) locateOnce((p) => { if (!this.last) this.map.setView([p.lat, p.lon], 15); });
    this.startWatch();
  },
  redraw() {
    if (!this.map) return;
    this.line.setLatLngs(this.s.points.map((p) => [p.lat, p.lon]));
    this.wptLayer.clearLayers();
    for (const w of this.s.waypoints) L.marker([w.lat, w.lon], { icon: emojiIcon(wptEmoji(w.type)) }).addTo(this.wptLayer).bindPopup(esc(w.name));
  },
  setFollow(f) {
    this.follow = f; this.followIdx = 0; this.offRoute = false; this.nearWpts = new Set();
    if (f) localStorage.setItem('maprog-follow', JSON.stringify(f)); else localStorage.removeItem('maprog-follow');
    this.drawFollow();
    if (!f && this.s.status === 'idle') this.stopWatch();
  },
  drawFollow() {
    if (!this.map) return;
    this.followLayer.clearLayers();
    const bar = $('#followBar');
    if (!this.follow) { bar.classList.add('hidden'); return; }
    const g = drawTrack(this.map, this.follow.points, this.follow.waypoints, '#FF9800');
    g.eachLayer((l) => this.followLayer.addLayer(l)); this.map.removeLayer(g);
    bar.classList.remove('hidden'); bar.classList.add('ok');
    $('#followTxt').textContent = `🧭 Siguiendo: ${this.follow.name}`;
    if (!this.last) this.map.fitBounds(this.followLayer.getBounds().pad(0.1));
  },
  startWatch() {
    if (this.watchId != null || !navigator.geolocation) return;
    $('#gpsInfo').textContent = 'Buscando GPS…';
    this.watchId = navigator.geolocation.watchPosition((p) => this.onPos(p), (e) => { $('#gpsInfo').textContent = geoErr(e); if (e.code === 1) toast(geoErr(e), 5000); },
      { enableHighAccuracy: true, maximumAge: 0, timeout: 30000 });
  },
  stopWatch() {
    if (this.watchId != null) navigator.geolocation.clearWatch(this.watchId);
    this.watchId = null; $('#gpsInfo').textContent = 'GPS apagado';
  },
  onPos(p) {
    const c = p.coords;
    const pt = { lat: c.latitude, lon: c.longitude, ele: c.altitude != null ? c.altitude : NaN, time: p.timestamp || Date.now(), acc: c.accuracy, speed: c.speed };
    this.last = pt;
    $('#gpsInfo').textContent = `GPS ±${Math.round(c.accuracy)} m`;
    $('#rAcc').textContent = `±${Math.round(c.accuracy)} m`;
    $('#rAlt').textContent = isNaN(pt.ele) ? '–' : Fmt.m(pt.ele);
    if (this.map) {
      if (!this.posMk) { this.posMk = L.marker([pt.lat, pt.lon], { icon: posIcon(), zIndexOffset: 1000 }).addTo(this.map); this.accC = L.circle([pt.lat, pt.lon], { radius: c.accuracy, color: '#1E88E5', weight: 1, fillOpacity: 0.1 }).addTo(this.map); }
      this.posMk.setLatLng([pt.lat, pt.lon]); this.accC.setLatLng([pt.lat, pt.lon]).setRadius(c.accuracy);
      if (!this.centered) { this.centered = true; this.map.setView([pt.lat, pt.lon], 16); } else if (this.autoCenter && state.tab === 'record') this.map.panTo([pt.lat, pt.lon], { animate: true });
    }
    if (this.s.status === 'recording' && c.accuracy <= 50) {
      const prev = this.s.points.at(-1);
      const d = prev ? TM.d(prev, pt) : Infinity;
      const jump = prev && d > 3 && pt.time - prev.time < (1000 * d) / 70; // salto imposible (>250 km/h)
      if ((!prev || d >= 3 || pt.time - prev.time > 20000) && !jump) {
        this.s.points.push({ lat: pt.lat, lon: pt.lon, ele: isNaN(pt.ele) ? (prev ? prev.ele : 0) : Math.round(pt.ele * 10) / 10, time: pt.time, noEle: isNaN(pt.ele) || undefined });
        this.line.addLatLng([pt.lat, pt.lon]);
        this.save();
      }
    }
    if (this.follow) this.checkFollow(pt);
  },
  checkFollow(pt) {
    const f = this.follow.points;
    let [i, d] = TM.nearest(f, pt.lat, pt.lon, Math.max(0, this.followIdx - 20), 400);
    if (d > 60) [i, d] = TM.nearest(f, pt.lat, pt.lon);
    const bar = $('#followBar'), txt = $('#followTxt');
    const dStart = TM.d(f[0], pt);
    if (this.s.status !== 'recording' && this.followIdx === 0 && d > 200) {
      bar.classList.remove('ok');
      txt.innerHTML = `El inicio está a ${Fmt.km(dStart)} · <a href="https://maps.apple.com/?daddr=${f[0].lat},${f[0].lon}&dirflg=w" target="_blank">Cómo llegar</a>`;
      return;
    }
    this.followIdx = i;
    const cum = this.follow._cum || (this.follow._cum = TM.cumulative(f));
    const left = cum[cum.length - 1] - cum[i];
    if (d > 40) {
      bar.classList.remove('ok');
      txt.textContent = `⚠️ Te has salido de la ruta (${Math.round(d)} m)`;
      if (!this.offRoute) { this.offRoute = true; this.beep(3); }
    } else {
      if (this.offRoute) { this.offRoute = false; this.beep(1); }
      bar.classList.add('ok');
      txt.textContent = i >= f.length - 3 && left < 60 ? '🏁 ¡Has llegado al final!' : `🧭 En ruta · quedan ${Fmt.km(left)}`;
    }
    (this.follow.waypoints || []).forEach((w, k) => {
      if (!this.nearWpts.has(k) && TM.dist(w.lat, w.lon, pt.lat, pt.lon) < 30) { this.nearWpts.add(k); toast(`${wptEmoji(w.type)} Cerca de: ${w.name}`, 4000); this.beep(1); }
    });
  },
  beep(n = 1) {
    try {
      if (navigator.vibrate) navigator.vibrate(n > 1 ? [300, 150, 300, 150, 300] : 200);
      if (!this.audio) return;
      for (let k = 0; k < n; k++) {
        const o = this.audio.createOscillator(), g = this.audio.createGain();
        o.frequency.value = 880; g.gain.value = 0.25; o.connect(g); g.connect(this.audio.destination);
        const t0 = this.audio.currentTime + k * 0.35; o.start(t0); o.stop(t0 + 0.2);
      }
    } catch {}
  },
  async lockScreen() {
    try { if ('wakeLock' in navigator) this.wake = await navigator.wakeLock.request('screen'); } catch {}
  },
  unlockScreen() { try { this.wake && this.wake.release(); } catch {} this.wake = null; },
  elapsed() {
    const s = this.s; if (!s.startedAt) return 0;
    const end = s.status === 'paused' ? s.pausedAt : Date.now();
    return (end - s.startedAt - s.pausedMs) / 1000;
  },
  tick() {
    if (this.s.status === 'idle') return;
    const st = TM.stats(this.s.points);
    $('#rTime').textContent = Fmt.dur(this.elapsed());
    $('#rDist').textContent = Fmt.km(st.distanceM);
    $('#rGain').textContent = Fmt.m(st.elevGainM);
    const sp = this.last && this.last.speed != null && this.last.speed >= 0 ? this.last.speed * 3.6 : 0;
    $('#rSpeed').textContent = Fmt.num1(this.s.status === 'recording' ? sp : 0);
  },
  renderCtl() {
    const c = $('#recCtl'), st = this.s.status;
    if (st === 'idle') c.innerHTML = '<button class="round big r-red" id="cStart" aria-label="Grabar">●</button>';
    else if (st === 'recording') c.innerHTML = '<button class="round small" id="cWpt" aria-label="Waypoint">📍</button><button class="round big r-o" id="cPause" aria-label="Pausar">❚❚</button><button class="round small" id="cStop" aria-label="Terminar">■</button>';
    else c.innerHTML = '<button class="round small" id="cWpt" aria-label="Waypoint">📍</button><button class="round big r-red" id="cResume" aria-label="Seguir grabando">●</button><button class="round small" id="cStop" aria-label="Terminar">■</button>';
    const on = (id, f) => { const b = $(id, c); if (b) b.onclick = f; };
    on('#cStart', () => this.start());
    on('#cPause', () => this.pause());
    on('#cResume', () => this.resume());
    on('#cStop', () => this.stop());
    on('#cWpt', () => this.addWaypoint());
    $$('nav.tabs .rec .i')[0].textContent = st === 'recording' ? '❚❚' : '●';
  },
  initAudio() { try { this.audio = this.audio || new (window.AudioContext || window.webkitAudioContext)(); this.audio.resume(); } catch {} },
  start() {
    this.initAudio();
    this.s = { status: 'recording', points: [], waypoints: [], startedAt: Date.now(), pausedMs: 0, pausedAt: 0 };
    this.save(); this.redraw(); this.renderCtl(); this.startWatch(); this.lockScreen();
    if (!localStorage.getItem('maprog-rec-tip')) {
      localStorage.setItem('maprog-rec-tip', '1');
      const s = sheet(`<h2>Antes de empezar</h2><p>iPhone no deja que las web apps usen el GPS con la pantalla bloqueada. Maprog mantiene la pantalla encendida mientras grabas.</p><p><b>Consejo:</b> baja el brillo y no cambies de app. Si la bloqueas, el tramo sin señal se unirá con una línea recta al volver.</p><button class="btn block">Entendido</button>`);
      $('button', s.el).onclick = s.close;
    }
  },
  pause() { this.s.status = 'paused'; this.s.pausedAt = Date.now(); this.save(); this.renderCtl(); this.unlockScreen(); },
  resume() { this.initAudio(); this.s.pausedMs += Date.now() - this.s.pausedAt; this.s.status = 'recording'; this.save(); this.renderCtl(); this.lockScreen(); },
  addWaypoint() {
    const here = this.last || this.s.points.at(-1);
    if (!here) return toast('Esperando señal GPS…');
    const s = sheet(`<h2>Nuevo waypoint</h2>
      <label class="f">Tipo</label><select class="inp" id="wT">${WPT_TYPES.map((w) => `<option value="${w[0]}">${w[1]}</option>`).join('')}</select>
      <label class="f">Nombre</label><input class="inp" id="wN" placeholder="Nombre">
      <label class="f">Descripción</label><textarea class="inp" id="wD" placeholder="Opcional"></textarea>
      <label class="f">Foto</label><input type="file" accept="image/*" id="wP" class="inp">
      <img id="wPrev" class="hidden" style="width:100%;border-radius:10px;margin-top:8px">
      <button class="btn block" style="margin-top:14px" id="wOk">Guardar waypoint</button>`);
    let photoData = null;
    $('#wP', s.el).onchange = async (e) => { const f = e.target.files[0]; if (!f) return; photoData = await compressImage(f); const im = $('#wPrev', s.el); im.src = photoData; im.classList.remove('hidden'); };
    $('#wOk', s.el).onclick = () => {
      const type = $('#wT', s.el).value;
      const w = { lat: here.lat, lon: here.lon, ele: isNaN(here.ele) ? 0 : Math.round(here.ele || 0), name: $('#wN', s.el).value.trim() || wptLabel(type).split(' ').slice(1).join(' '), type, description: $('#wD', s.el).value.trim(), photo: null };
      if (photoData) w.photoData = photoData;
      this.s.waypoints.push(w);
      try { this.save(); } catch {}
      this.redraw(); s.close(); toast(`${wptEmoji(type)} Waypoint guardado`);
    };
  },
  async stop() {
    if (this.s.points.length < 2) {
      if (await confirmSheet('La ruta no tiene puntos suficientes. ¿Descartarla?', 'Descartar', true)) this.reset();
      return;
    }
    if (this.s.status === 'recording') this.pause();
    const def = `Ruta del ${new Date(this.s.startedAt).toLocaleDateString('es-ES', { day: 'numeric', month: 'long' })}`;
    const st = TM.stats(this.s.points);
    const s = sheet(`<h2>Guardar ruta</h2>
      <div class="muted">${Fmt.km(st.distanceM)} · ⬆ ${Fmt.m(st.elevGainM)} · ${Fmt.dur(this.elapsed())}</div>
      <label class="f">Nombre</label><input class="inp" id="sN" value="${esc(def)}" maxlength="120">
      <label class="f">Actividad</label><select class="inp" id="sA">${ACTIVITIES.map((a) => `<option value="${a[0]}">${a[2]} ${a[1]}</option>`).join('')}</select>
      <label class="f">Dificultad</label><select class="inp" id="sD">${DIFF.map((d, i) => `<option value="${i + 1}" ${i === 1 ? 'selected' : ''}>${d}</option>`).join('')}</select>
      <label class="f">Descripción</label><textarea class="inp" id="sDe" placeholder="Cuenta cómo es la ruta"></textarea>
      <label class="row" style="margin-top:12px"><input type="checkbox" id="sP" checked> Ruta pública (visible en Explora)</label>
      <label class="row" style="margin-top:8px"><input type="checkbox" id="sU" ${Auth.user ? 'checked' : 'disabled'}> Subir a Maprog ${Auth.user ? '' : '<span class="muted">(inicia sesión)</span>'}</label>
      <div class="row" style="margin-top:16px"><button class="btn red" id="sX">Descartar</button><button class="btn sec2" id="sC" style="flex:1">Seguir grabando</button><button class="btn" id="sOk" style="flex:1">Guardar</button></div>`);
    if (this.follow) $('#sN', s.el).value = this.follow.name;
    $('#sC', s.el).onclick = () => { s.close(); this.resume(); };
    $('#sX', s.el).onclick = async () => { if (await confirmSheet('¿Descartar la ruta grabada?', 'Descartar', true)) { s.close(); this.reset(); } };
    $('#sOk', s.el).onclick = async (e) => {
      e.target.disabled = true; e.target.textContent = 'Guardando…';
      let points = this.s.points;
      if (points.some((p) => p.noEle)) points = await fillElevations(points);
      const t = {
        id: `r_${Date.now()}`, origin: 'recorded', name: $('#sN', s.el).value.trim() || def, activity: $('#sA', s.el).value,
        difficulty: +$('#sD', s.el).value, description: $('#sDe', s.el).value.trim(), isPublic: $('#sP', s.el).checked,
        points: points.map(({ lat, lon, ele, time }) => ({ lat, lon, ele, time })), waypoints: this.s.waypoints, createdAt: Date.now(),
        remoteId: null, pending: $('#sU', s.el).checked,
      };
      await DB.put(t);
      s.close(); this.reset();
      toast('✅ Ruta guardada en el iPhone');
      if (t.pending) Sync.run();
      showTab('profile'); openLocalTrail(t.id);
    };
  },
  reset() {
    this.s = { status: 'idle', points: [], waypoints: [], startedAt: 0, pausedMs: 0, pausedAt: 0 };
    localStorage.removeItem(REC_KEY);
    this.unlockScreen(); this.redraw(); this.renderCtl();
    ['#rTime', '#rDist', '#rGain'].forEach((id, i) => { $(id).textContent = ['00:00', '0 m', '0 m'][i]; });
    $('#rSpeed').textContent = '0,0';
    if (!this.follow && state.tab !== 'record') this.stopWatch();
  },
};

// Si el iPhone no dio altitud, se calcula con el modelo del terreno (Copernicus DEM vía Open-Meteo)
async function fillElevations(points) {
  try {
    const out = points.map((p) => ({ ...p }));
    for (let i = 0; i < out.length; i += 100) {
      const chunk = out.slice(i, i + 100);
      const url = `https://api.open-meteo.com/v1/elevation?latitude=${chunk.map((p) => p.lat.toFixed(5)).join(',')}&longitude=${chunk.map((p) => p.lon.toFixed(5)).join(',')}`;
      const j = await (await fetch(url)).json();
      (j.elevation || []).forEach((e, k) => { if (chunk[k].noEle && e != null) out[i + k].ele = e; });
    }
    return out;
  } catch { return points; }
}

function compressImage(file, max = 1280) {
  return new Promise((res, rej) => {
    const img = new Image();
    img.onload = () => {
      const k = Math.min(1, max / Math.max(img.width, img.height));
      const c = document.createElement('canvas'); c.width = Math.round(img.width * k); c.height = Math.round(img.height * k);
      c.getContext('2d').drawImage(img, 0, 0, c.width, c.height);
      URL.revokeObjectURL(img.src);
      res(c.toDataURL('image/jpeg', 0.8));
    };
    img.onerror = rej;
    img.src = URL.createObjectURL(file);
  });
}

// ---------------- PERFIL ----------------
async function renderProfile() {
  const box = $('#profileBody');
  const local = await DB.all();
  const u = Auth.user, pr = Auth.profile;
  let html = '';
  if (isIOS && !isStandalone()) {
    html += `<div class="sec"><div class="tip"><b>📲 Instala Maprog en tu iPhone</b><br>En Safari pulsa <b>Compartir</b> (el cuadrado con la flecha ↑) y luego <b>«Añadir a pantalla de inicio»</b>. Se abrirá como una app, a pantalla completa.</div></div>`;
  }
  if (!sb) html += '<div class="sec"><div class="tip">No se ha podido conectar con el servidor. Puedes grabar e importar rutas igualmente.</div></div>';
  else if (!u) {
    html += `<div class="sec"><div class="card">
      <div class="tabsmall"><button class="on" data-m="in">Iniciar sesión</button><button data-m="up">Crear cuenta</button></div>
      <div id="fUser" class="hidden"><label class="f">Nombre de usuario</label><input class="inp" id="aU" autocapitalize="none" autocomplete="username" minlength="3" maxlength="30"></div>
      <label class="f">Email</label><input class="inp" id="aE" type="email" autocapitalize="none" autocomplete="email">
      <label class="f">Contraseña</label><input class="inp" id="aP" type="password" autocomplete="current-password" minlength="6">
      <button class="btn block" style="margin-top:14px" id="aGo">Entrar</button>
      <p class="muted" style="margin-bottom:0">Es la misma cuenta que en Maprog para Android.</p>
    </div></div>`;
  } else {
    html += `<div class="sec"><div class="row"><div class="av">${esc((pr?.username || u.email || '?')[0].toUpperCase())}</div><div style="flex:1;min-width:0"><b style="font-size:18px">${esc(pr?.username || '')}</b><div class="muted" style="overflow:hidden;text-overflow:ellipsis">${esc(u.email || '')}</div><div class="muted" id="pCounts"></div></div><button class="btn sec2" id="pOut" style="padding:6px 10px">Salir</button></div>
      <label class="f">Sobre mí</label><div class="row"><input class="inp" id="pBio" value="${esc(pr?.bio || '')}" maxlength="300" placeholder="Cuenta algo sobre ti"><button class="btn" id="pBioOk">OK</button></div></div>
      <div class="sec" style="padding-bottom:0"><h3>Mis rutas en Maprog</h3></div><div class="list" id="pRemote"><div class="muted">Cargando…</div></div>`;
  }
  html += `<div class="sec" style="padding-bottom:0"><div class="row"><h3 style="flex:1;margin:0">En este iPhone (${local.length})</h3><button class="btn sec2" id="pImport" style="padding:6px 12px">📂 Importar GPX</button></div></div>
    <div class="list" style="margin-top:8px">${local.length ? local.map((t) => {
      const s = TM.stats(t.points); const a = act(t.activity);
      const tag = t.origin === 'saved' ? '💾 Guardada' : t.remoteId ? '☁️ Subida' : t.pending ? '⏳ Pendiente de subir' : '📱 Solo en el iPhone';
      return `<div class="card trail" data-local="${esc(t.id)}"><div class="em">${a[2]}</div><div style="flex:1;min-width:0"><div class="t">${esc(t.name)}</div><div class="s">${tag} · ${Fmt.date(t.createdAt)}</div><div class="m"><span>📏 ${Fmt.km(s.distanceM)}</span><span>⬆ ${Fmt.m(s.elevGainM)}</span>${s.totalTimeS ? `<span>⏱ ${Fmt.hm(s.totalTimeS)}</span>` : ''}</div></div></div>`;
    }).join('') : '<div class="empty" style="padding:20px">Aún no hay rutas. Graba una o guárdala desde Explora.</div>'}</div>
    <div class="sec muted" style="font-size:12px">Maprog ${VERSION} para iPhone · Software libre (GPL-3.0) · <a href="https://github.com/iparsan/maprog" target="_blank" rel="noopener">Código</a><br>Mapas © OpenStreetMap (ODbL), OpenTopoMap (CC-BY-SA), PNOA © IGN. Altitudes: Copernicus DEM vía Open-Meteo.<br>Proyecto educativo independiente.</div>`;
  box.innerHTML = html;

  $$('[data-local]', box).forEach((c) => { c.onclick = () => openLocalTrail(c.dataset.local); });
  $('#pImport', box).onclick = () => $('#gpxFile').click();
  if (sb && !u) {
    let mode = 'in';
    $$('.tabsmall button', box).forEach((b) => { b.onclick = () => {
      mode = b.dataset.m; $$('.tabsmall button', box).forEach((x) => x.classList.toggle('on', x === b));
      $('#fUser', box).classList.toggle('hidden', mode !== 'up'); $('#aGo', box).textContent = mode === 'up' ? 'Crear cuenta' : 'Entrar';
      $('#aP', box).autocomplete = mode === 'up' ? 'new-password' : 'current-password';
    }; });
    $('#aGo', box).onclick = async (e) => {
      const email = $('#aE', box).value.trim(), password = $('#aP', box).value, username = $('#aU', box).value.trim();
      if (!email || password.length < 6) return toast('Email y contraseña (mínimo 6 caracteres)');
      if (mode === 'up' && !/^[A-Za-z0-9_.]{3,30}$/.test(username)) return toast('Usuario: 3–30 letras, números, _ o .');
      e.target.disabled = true;
      const { data, error } = mode === 'up'
        ? await sb.auth.signUp({ email, password, options: { data: { username } } })
        : await sb.auth.signInWithPassword({ email, password });
      e.target.disabled = false;
      if (error) return toast(traduceAuth(error.message), 4000);
      if (mode === 'up' && !data.session) {
        const s = sheet(`<h2>📧 Revisa tu correo</h2><p>Te hemos enviado un enlace para confirmar la cuenta. Después vuelve aquí e inicia sesión.</p><button class="btn block">Vale</button>`);
        $('button', s.el).onclick = s.close;
      }
    };
  }
  if (u) {
    $('#pOut', box).onclick = async () => { if (await confirmSheet('¿Cerrar sesión?', 'Salir')) { await sb.auth.signOut(); } };
    $('#pBioOk', box).onclick = async () => {
      const { error } = await sb.from('profiles').update({ bio: $('#pBio', box).value.trim() }).eq('id', u.id);
      if (error) return toast(error.message);
      toast('Guardado'); Auth.loadProfile();
    };
    const [{ data: tr }, fol, fwr] = await Promise.all([
      sb.from('trail_feed').select(FEED_COLS).eq('user_id', u.id).order('created_at', { ascending: false }).limit(100),
      sb.from('follows').select('followee_id', { count: 'exact', head: true }).eq('follower_id', u.id),
      sb.from('follows').select('follower_id', { count: 'exact', head: true }).eq('followee_id', u.id),
    ]).catch(() => [{ data: null }, {}, {}]);
    const rb = $('#pRemote', box); if (!rb) return;
    if ($('#pCounts', box)) $('#pCounts', box).textContent = `${fwr.count ?? 0} seguidores · ${fol.count ?? 0} siguiendo`;
    rb.innerHTML = tr ? (tr.length ? tr.map(trailCard).join('') : '<div class="muted">Aún no has subido rutas.</div>') : '<div class="muted">Sin conexión</div>';
    $$('[data-id]', rb).forEach((c) => { c.onclick = () => openRemoteTrail(c.dataset.id); });
  }
}
function traduceAuth(m) {
  if (/invalid login/i.test(m)) return 'Email o contraseña incorrectos';
  if (/not confirmed/i.test(m)) return 'Confirma tu email con el enlace que te enviamos';
  if (/already registered/i.test(m)) return 'Ese email ya tiene cuenta';
  return m;
}

$('#gpxFile').addEventListener('change', async (e) => {
  const f = e.target.files[0]; e.target.value = '';
  if (!f) return;
  try {
    const g = Gpx.parse(await f.text());
    if (g.points.length < 2) throw new Error('El GPX no tiene track');
    const t = { id: `i_${Date.now()}`, origin: 'imported', name: g.name || f.name.replace(/\.gpx$/i, ''), description: g.description, activity: g.activity, difficulty: 2, isPublic: true, points: g.points, waypoints: g.waypoints, createdAt: Date.now(), remoteId: null, pending: false };
    if (t.points.every((p) => !p.ele)) { t.points.forEach((p) => { p.noEle = true; }); t.points = (await fillElevations(t.points)).map(({ lat, lon, ele, time }) => ({ lat, lon, ele, time })); }
    await DB.put(t);
    toast(`📂 «${t.name}» importada`);
    renderProfile(); openLocalTrail(t.id);
  } catch (err) { toast(err.message || 'No se pudo leer el archivo'); }
});

// ---------------- Arranque ----------------
(async function boot() {
  Explore.init();
  Rec.init();
  await Auth.init();
  Explore.onShow();
  Sync.run();
  if (Rec.s.status !== 'idle') showTab('record');
  if ('serviceWorker' in navigator && location.protocol !== 'file:') navigator.serviceWorker.register('sw.js').catch((e) => console.warn('SW', e));
  if (isIOS && !isStandalone() && !localStorage.getItem('maprog-install-tip')) {
    localStorage.setItem('maprog-install-tip', '1');
    const s = sheet(`<h2>📲 Instala Maprog</h2><p>Para usarla como una app: en Safari pulsa <b>Compartir</b> <span style="font-size:18px">⎋</span> y elige <b>«Añadir a pantalla de inicio»</b>.</p><p class="muted">No hace falta la App Store. Funciona con tu cuenta de Maprog de Android.</p><button class="btn block">Vale</button>`);
    $('button', s.el).onclick = s.close;
  }
})();
