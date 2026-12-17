// Builds both views, checks them (centroids on the body, no overlaps) and writes out/atlas.json
// and out/preview.html. Usage: node render.js front back
const fs = require('fs');
const path = require('path');
const OUT = path.join(__dirname, 'out');
fs.mkdirSync(OUT, { recursive: true });
const G = require('./geo');
const views = {};
for (const v of process.argv.slice(2).length ? process.argv.slice(2) : ['front']) {
  const G0 = require('./geo');
  G0.J.phase = 1; G0.J.cuts = {};
  require('./' + v).build();
  G0.J.phase = 2;
  views[v] = require('./' + v).build();
}
const hues = {};
let hi = 0;
const palette = ['#e6194b','#3cb44b','#ffe119','#4363d8','#f58231','#911eb4','#46f0f0','#f032e6','#bcf60c','#fabebe','#008080','#e6beff','#9a6324','#fffac8','#800000','#aaffc3','#808000','#ffd8b1','#000075','#808080'];
const hue = (m) => m ? (hues[m] ??= palette[hi++ % palette.length]) : '#b9b9c2';

function expand(parts) {
  const out = [];
  for (const p of parts) {
    out.push({ ...p, d: G.toD(p.segs), poly: G.flatten(p.segs) });
    if (p.mirror) {
      const m = G.mirrorSegs(p.segs);
      out.push({ ...p, name: p.name + ' (left)', d: G.toD(m), poly: G.flatten(m) });
    }
  }
  return out;
}

function svgView(v, ox, mode) {
  const { sil, parts } = views[v];
  const sd = G.toD(sil);
  const ex = expand(parts);
  const fill = (p) => mode === 'debug' ? hue(p.muscle) : (p.muscle ? '#3a3a44' : '#2c2c34');
  const accent = { CHEST: 1, QUADS: 0.7, BICEPS: 0.4, LATS: 1, GLUTES: 0.5, TRAPS: 0.3 };
  const appFill = (p) => {
    if (mode !== 'app') return fill(p);
    const a = accent[p.muscle];
    return a ? `rgba(255,122,48,${0.3 + 0.7 * a})` : fill(p);
  };
  const base = mode === 'debug' ? '#ddd' : '#23232a';
  let s = `<g transform="translate(${ox} 0)"><clipPath id="c${v}${ox}"><path d="${sd}"/></clipPath>`;
  s += `<path d="${sd}" fill="${base}"/>`;
  s += `<g clip-path="url(#c${v}${ox})">`;
  for (const p of ex) s += `<path d="${p.d}" fill="${appFill(p)}"><title>${p.name}</title></path>`;
  for (const p of ex) s += `<path d="${p.d}" fill="none" stroke="${base}" stroke-width="0.8" stroke-linejoin="round"/>`;
  s += `<path d="${sd}" fill="none" stroke="${base}" stroke-width="1.6"/>`;
  s += `</g></g>`;
  return s;
}

function checks(v) {
  const { sil, parts } = views[v];
  const silPoly = G.flatten(sil);
  const ex = expand(parts);
  let bad = 0;
  for (const p of ex) {
    const c = G.centroid(p.poly);
    if (!G.inside(silPoly, c[0], c[1])) { console.log(`${v}: centroid outside body: ${p.name}`); bad++; }
    for (const q of p.poly) if (q[0] < 0 || q[0] > 100 || q[1] < 0 || q[1] > 220) { console.log(`${v}: out of grid ${p.name}`); bad++; break; }
  }
  const overlaps = {};
  for (let y = 0.25; y < 220; y += 0.5) for (let x = 0.25; x < 100; x += 0.5) {
    const hit = ex.filter((p) => G.inside(p.poly, x, y));
    if (hit.length > 1) { const k = hit.map((h) => h.name).join(' / '); overlaps[k] = (overlaps[k] || 0) + 1; }
  }
  for (const [k, n] of Object.entries(overlaps)) { console.log(`${v}: overlap ${k}: ${n}`); bad++; }
  const muscles = ex.filter((p) => p.muscle).length;
  console.log(`${v}: ${ex.length} parts, ${muscles} muscle parts, problems ${bad}`);
}

const names = Object.keys(views);
const W = 100 * names.length;
let body = '';
for (const mode of ['debug', 'app']) {
  let g = '';
  names.forEach((v, i) => g += svgView(v, i * 100, mode));
  const bg = mode === 'debug' ? '#fff' : '#17171c';
  body += `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${W} 220" width="${W * 6}" height="1320" style="background:${bg}">${g}</svg>`;
}
// small: both views at 56 dp (about 154 px on the phone)
{
  let g = '';
  names.forEach((v, i) => g += svgView(v, i * 100, 'app'));
  body += `<div style="padding:20px;background:#17171c"><svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${W} 220" height="154">${g}</svg></div>`;
}
fs.writeFileSync(path.join(OUT, 'preview.html'), `<html><body style="margin:0;display:flex;gap:0">${body}</body></html>`);
names.forEach(checks);
fs.writeFileSync(path.join(OUT, 'atlas.json'), JSON.stringify(Object.fromEntries(names.map((v) => [v, {
  sil: G.toD(views[v].sil),
  parts: views[v].parts.map((p) => ({ name: p.name, muscle: p.muscle, mirror: p.mirror, d: G.toD(p.segs) })),
}])), null, 1));
