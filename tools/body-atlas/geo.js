// Small geometry kit for authoring the body atlas: boundaries are chains of
// line/cubic segments, cells are built from pieces of boundaries so that
// neighbouring cells share their edges exactly.

const r2 = (v) => Math.round(v * 100) / 100;

function parse(d) {
  const tok = d.match(/[A-Za-z]|[-+]?(?:\d+\.?\d*|\.\d+)/g);
  let i = 0, cmd = null, x = 0, y = 0;
  const segs = [];
  let start = null;
  const num = () => parseFloat(tok[i++]);
  while (i < tok.length) {
    if (/[A-Za-z]/.test(tok[i])) cmd = tok[i++];
    if (cmd === 'M') { x = num(); y = num(); start = [x, y]; cmd = 'L'; continue; }
    if (cmd === 'L') { const p = [num(), num()]; segs.push({ t: 'L', p: [[x, y], p] }); [x, y] = p; continue; }
    if (cmd === 'C') {
      const c1 = [num(), num()], c2 = [num(), num()], p = [num(), num()];
      segs.push({ t: 'C', p: [[x, y], c1, c2, p] }); [x, y] = p; continue;
    }
    throw new Error('bad cmd ' + cmd);
  }
  return segs;
}

const lerp = (a, b, t) => [a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t];

function splitSeg(s, t) {
  if (s.t === 'L') {
    const m = lerp(s.p[0], s.p[1], t);
    return [{ t: 'L', p: [s.p[0], m] }, { t: 'L', p: [m, s.p[1]] }];
  }
  const [p0, p1, p2, p3] = s.p;
  const a = lerp(p0, p1, t), b = lerp(p1, p2, t), c = lerp(p2, p3, t);
  const d = lerp(a, b, t), e = lerp(b, c, t), f = lerp(d, e, t);
  return [{ t: 'C', p: [p0, a, d, f] }, { t: 'C', p: [f, e, c, p3] }];
}

function evalSeg(s, t) {
  if (s.t === 'L') return lerp(s.p[0], s.p[1], t);
  return splitSeg(s, t)[0].p[3];
}

function revSeg(s) { return { t: s.t, p: [...s.p].reverse() }; }

// A boundary is a chain; u runs from 0 to segs.length.
class Bound {
  constructor(name, segs) { this.name = name; this.segs = segs; }
  get n() { return this.segs.length; }
  at(u) {
    u = Math.max(0, Math.min(this.n, u));
    const k = Math.min(this.n - 1, Math.floor(u));
    return evalSeg(this.segs[k], u - k);
  }
  // segments between u0 and u1 (reversed when u1 < u0)
  sub(u0, u1) {
    const rev = u1 < u0;
    let a = Math.min(u0, u1), b = Math.max(u0, u1);
    const out = [];
    for (let k = Math.floor(a); k < Math.ceil(b) && k < this.n; k++) {
      let s = this.segs[k];
      const lo = Math.max(a, k) - k, hi = Math.min(b, k + 1) - k;
      if (hi - lo < 1e-9) continue;
      if (hi < 1) s = splitSeg(s, hi)[0];
      if (lo > 0) s = splitSeg(s, lo / hi)[1];
      out.push(s);
    }
    if (rev) return out.reverse().map(revSeg);
    return out;
  }
  near(x, y) {
    let best = 0, bd = Infinity;
    const steps = 400 * this.n;
    for (let i = 0; i <= steps; i++) {
      const u = (i / steps) * this.n;
      const p = this.at(u);
      const d = Math.hypot(p[0] - x, p[1] - y);
      if (d < bd) { bd = d; best = u; }
    }
    let lo = Math.max(0, best - this.n / steps), hi = Math.min(this.n, best + this.n / steps);
    for (let it = 0; it < 60; it++) {
      const m1 = lo + (hi - lo) / 3, m2 = hi - (hi - lo) / 3;
      const d1 = Math.hypot(this.at(m1)[0] - x, this.at(m1)[1] - y);
      const d2 = Math.hypot(this.at(m2)[0] - x, this.at(m2)[1] - y);
      if (d1 < d2) hi = m2; else lo = m1;
    }
    return (lo + hi) / 2;
  }
}

const B = {};
function bound(name, d) { B[name] = new Bound(name, parse(d)); return B[name]; }
// A boundary through given points: each point is [x,y] or {on:'NAME', near:[x,y]} (snapped).
function P(p) {
  if (Array.isArray(p)) return p;
  const b = B[p.on];
  const u = p.u !== undefined ? p.u : b.near(p.near[0], p.near[1]);
  return b.at(u);
}
const fmt = (p) => `${r2(p[0])} ${r2(p[1])}`;
// curve: list of [P0, c1, c2, P1, c1, c2, P2 ...] (cubic) where c's are plain points; or 'L' lines
function curve(name, pts) {
  const segs = [];
  let cur = P(pts[0]);
  let i = 1;
  while (i < pts.length) {
    if (pts[i] === 'L') { const p = P(pts[i + 1]); segs.push({ t: 'L', p: [cur, p] }); cur = p; i += 2; continue; }
    const c1 = P(pts[i]), c2 = P(pts[i + 1]), p = P(pts[i + 2]);
    segs.push({ t: 'C', p: [cur, c1, c2, p] }); cur = p; i += 3;
  }
  B[name] = new Bound(name, segs);
  return B[name];
}
const U = (name, x, y) => B[name].near(x, y);

// piece helpers for cells. Pass 1 records where cells cut each boundary; pass 2 cuts every
// use of a boundary at all of those places, so neighbours get identical pieces.
const J = { phase: 1, cuts: {} };
function E(name, from, to) {
  const b = B[name];
  const u0 = typeof from === 'number' ? from : (from === 'start' ? 0 : from === 'end' ? b.n : b.near(from[0], from[1]));
  const u1 = typeof to === 'number' ? to : (to === 'start' ? 0 : to === 'end' ? b.n : b.near(to[0], to[1]));
  const cuts = (J.cuts[name] ??= []);
  if (J.phase === 1) { cuts.push(u0, u1); return b.sub(u0, u1); }
  const lo = Math.min(u0, u1), hi = Math.max(u0, u1);
  const inner = [...new Set(cuts.filter((c) => c > lo + 1e-7 && c < hi - 1e-7).map((c) => +c.toFixed(9)))].sort((a, z) => a - z);
  const stops = [lo, ...inner, hi];
  let out = [];
  for (let i = 0; i + 1 < stops.length; i++) out.push(...b.sub(stops[i], stops[i + 1]));
  if (u1 < u0) out = out.reverse().map(revSeg);
  return out;
}
// straight line from the end of the previous piece to point p
function Lto(p) { return { lineTo: P(p) }; }

function assemble(pieces, close = true, label = '') {
  const segs = [];
  let cur = null;
  for (const pc of pieces) {
    if (pc.lineTo) { segs.push({ t: 'L', p: [cur, pc.lineTo] }); cur = pc.lineTo; continue; }
    if (pc.length === 0) continue;
    if (cur) {
      const d = Math.hypot(pc[0].p[0][0] - cur[0], pc[0].p[0][1] - cur[1]);
      if (d > 0.06) console.warn(`[${label}] gap ${d.toFixed(3)} at ${fmt(cur)} -> ${fmt(pc[0].p[0])}`);
    }
    segs.push(...pc);
    cur = pc[pc.length - 1].p[pc[pc.length - 1].p.length - 1];
  }
  if (close && segs.length) {
    const first = segs[0].p[0];
    const d = Math.hypot(first[0] - cur[0], first[1] - cur[1]);
    if (d > 0.06) console.warn(`[${label}] not closed ${d.toFixed(3)} ${fmt(cur)} vs ${fmt(first)}`);
  }
  return segs;
}

function toD(segs) {
  let d = `M${fmt(segs[0].p[0])}`;
  let prevT = null;
  for (const s of segs) {
    if (s.t === 'L') d += `L${fmt(s.p[1])}`;
    else d += `C${fmt(s.p[1])} ${fmt(s.p[2])} ${fmt(s.p[3])}`;
  }
  return d + 'Z';
}

const mirrorPt = (p) => [100 - p[0], p[1]];
function mirrorSegs(segs) { return segs.map((s) => ({ t: s.t, p: s.p.map(mirrorPt) })); }
// symmetric closed shape from a right-half chain that starts and ends on x = 50
function sym(half) {
  const back = mirrorSegs(half).reverse().map(revSeg);
  return [...half, ...back];
}

// flatten for checks
function flatten(segs, steps = 8) {
  const pts = [segs[0].p[0]];
  for (const s of segs) {
    if (s.t === 'L') pts.push(s.p[1]);
    else for (let i = 1; i <= steps; i++) pts.push(evalSeg(s, i / steps));
  }
  return pts;
}
function inside(poly, x, y) {
  let c = false;
  for (let i = 0, j = poly.length - 1; i < poly.length; j = i++) {
    const [xi, yi] = poly[i], [xj, yj] = poly[j];
    if ((yi > y) !== (yj > y) && x < ((xj - xi) * (y - yi)) / (yj - yi) + xi) c = !c;
  }
  return c;
}
function centroid(poly) {
  let a = 0, cx = 0, cy = 0;
  for (let i = 0, j = poly.length - 1; i < poly.length; j = i++) {
    const f = poly[j][0] * poly[i][1] - poly[i][0] * poly[j][1];
    a += f; cx += (poly[j][0] + poly[i][0]) * f; cy += (poly[j][1] + poly[i][1]) * f;
  }
  a /= 2;
  return [cx / (6 * a), cy / (6 * a)];
}

module.exports = { J, B, bound, curve, P, U, E, Lto, assemble, toD, sym, mirrorSegs, flatten, inside, centroid, r2, fmt };
