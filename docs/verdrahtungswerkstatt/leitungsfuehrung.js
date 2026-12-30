// Wegsuche für die Leitungen der Montageplatte. Reine Rechnung ohne DOM.
// Jede Leitung kennt die schon verlegten und meidet Kreuzungen mit ihnen. Alle Kosten sind in Pixeln Umweg.
export const COST = {bend: 24, crossing: 70, crowded: 4, edge: 2};
// Abstand der Adern in einem Bündel und Mindestabstand zum Gehäuse.
const PITCH = 10, MARGIN = 1;
// So weit müssen parallele Leitungen auseinanderliegen, damit jede sichtbar und einzeln anklickbar bleibt.
export const GAP = 9.5;

// Verlegte Leitungen als waagerechte und senkrechte Strecken [Lage, von, bis].
export function lines(routes) {
  const result = {h: [], v: []};
  for (const points of routes) for (let i = 1; i < points.length; i++) {
    const [x, y] = points[i - 1], [u, v] = points[i];
    if (Math.abs(y - v) < .5) { if (Math.abs(x - u) > .5) result.h.push([y, Math.min(x, u), Math.max(x, u)]); }
    else if (Math.abs(x - u) < .5) result.v.push([x, Math.min(y, v), Math.max(y, v)]);
  }
  return result;
}

// Kreuzungen je Rasterschritt. Berührt eine Leitung einen Rasterpunkt, zählt sie je zur Hälfte vor und hinter ihm:
// Wer dort abbiegt und mitläuft, zahlt so nur die Hälfte.
function crossingTable(along, across, laid) {
  const steps = along.length - 1, table = new Float32Array(across.length * Math.max(steps, 1));
  for (const [position, from, to] of laid) {
    let k = 0;
    while (k < along.length && along[k] < position - .5) k++;
    if (!k && along[0] > position + .5 || k === along.length) continue;
    const touches = Math.abs(along[k] - position) <= .5;
    for (let row = 0; row < across.length; row++) {
      if (across[row] <= from + .5 || across[row] >= to - .5) continue;
      if (!touches) table[row * steps + k - 1]++;
      else { if (k) table[row * steps + k - 1] += .5; if (k < steps) table[row * steps + k] += .5; }
    }
  }
  return table;
}

// Ist zwischen den Gehäusen neben dieser Strecke noch Platz für eine weitere Ader?
function crowded(horizontal, position, from, to, boxes, laid, size) {
  let low = 8, high = size - 8;
  for (const r of boxes) {
    const near = horizontal ? r.t : r.l, far = horizontal ? r.b : r.r;
    if ((horizontal ? r.r : r.b) <= from || (horizontal ? r.l : r.t) >= to) continue;
    if (far <= position) low = Math.max(low, far); else if (near >= position) high = Math.min(high, near);
  }
  const room = Math.floor((high - low - 2 * MARGIN) / PITCH) + 1;
  let used = 0;
  for (const [p, a, b] of laid) if (p > low && p < high && a < to - .5 && b > from + .5 && ++used >= room) return true;
  return false;
}

// Strecke in Pixeln, auf der eine Leitung zu dicht neben anderen läuft.
export function tightLength(points, others) {
  const own = lines([points]), rest = lines(others);
  let sum = 0;
  for (const axis of ['h', 'v']) for (const [p, a, b] of own[axis]) for (const [q, c, d] of rest[axis])
    if (Math.abs(p - q) < GAP) {
      const shared = Math.min(b, d) - Math.max(a, c);
      // Auf derselben Bahn sieht schon eine kurze Berührung wie eine einzige Leitung aus.
      if (shared > 12) sum += shared; else if (Math.abs(p - q) < 3 && shared > 2) sum += 12;
    }
  return sum;
}

// Je Rasterschritt: Liegt schon eine Leitung zu dicht daneben?
function tightTable(along, across, laid) {
  const steps = along.length - 1, table = new Uint8Array(across.length * Math.max(steps, 1));
  for (const [position, from, to] of laid) for (let row = 0; row < across.length; row++) {
    if (Math.abs(across[row] - position) >= GAP) continue;
    for (let k = 0; k < steps; k++) if (along[k] < to - .5 && along[k + 1] > from + .5) table[row * steps + k] = 1;
  }
  return table;
}

function heapPush(heap, node) {
  let i = heap.push(node) - 1;
  while (i) {
    const parent = (i - 1) >> 1;
    if (heap[parent].score <= node.score) break;
    heap[i] = heap[parent]; i = parent;
  }
  heap[i] = node;
}
function heapPop(heap) {
  const top = heap[0], last = heap.pop();
  if (heap.length) {
    let i = 0;
    for (;;) {
      let child = 2 * i + 1;
      if (child >= heap.length) break;
      if (child + 1 < heap.length && heap[child + 1].score < heap[child].score) child++;
      if (heap[child].score >= last.score) break;
      heap[i] = heap[child]; i = child;
    }
    heap[i] = last;
  }
  return top;
}

// Kürzester Weg von a nach b um die Gehäuse. Start und Ziel bleiben im Raster, auch am Plattenrand, sonst endet die Suche nie.
export function findRoute(a, b, boxes, lane, width, height, laid = {h: [], v: []}, crossing = COST.crossing, exact = false) {
  if (boxes.some(r => [a, b].some(p => p.x > r.l && p.x < r.r && p.y > r.t && p.y < r.b))) return [];
  // Beim Nachbessern stehen die anderen Leitungen fest. Freie Bahnen liegen dann genau neben ihnen.
  const beside = list => exact ? list.filter(([, a, b]) => b - a > 40).flatMap(([p]) => [Math.round(p) - PITCH, Math.round(p) + PITCH]) : [];
  const axis = (from, to, edges, max) => [...new Set([from, to, ...edges.filter(v => v >= 8 && v <= max - 8)])].sort((p, q) => p - q);
  const xs = axis(a.x, b.x, [20, width - 20, ...beside(laid.v), ...boxes.flatMap(r => [r.l - lane, r.r + lane])], width);
  const ys = axis(a.y, b.y, [20, height - 16, ...beside(laid.h), ...boxes.flatMap(r => [r.t - lane, r.b + lane])], height);
  const cols = xs.length, rows = ys.length;
  // Gesperrte Schritte vorab eintragen: right[j][i] führt von i nach i+1, down[i][j] von j nach j+1.
  const right = new Uint8Array(cols * rows), down = new Uint8Array(cols * rows);
  for (const r of boxes) {
    for (let j = 0; j < rows; j++) if (ys[j] > r.t && ys[j] < r.b) for (let i = 0; i < cols - 1; i++) if (xs[i + 1] > r.l && xs[i] < r.r) right[j * cols + i] = 1;
    for (let i = 0; i < cols; i++) if (xs[i] > r.l && xs[i] < r.r) for (let j = 0; j < rows - 1; j++) if (ys[j + 1] > r.t && ys[j] < r.b) down[j * cols + i] = 1;
  }
  const crossRight = crossingTable(xs, ys, laid.v), crossDown = crossingTable(ys, xs, laid.h);
  const tightRight = exact && tightTable(xs, ys, laid.h), tightDown = exact && tightTable(ys, xs, laid.v);
  // Links neben allen Geräten beginnt schon der Rand der Platte.
  const rim = Math.max(20, Math.min(a.x, b.x, ...boxes.map(r => r.l)) - 1);
  const goalI = xs.indexOf(b.x), goalJ = ys.indexOf(b.y);
  const full = [new Uint8Array(cols * rows), new Uint8Array(cols * rows)];
  const best = new Float64Array(cols * rows * 2).fill(Infinity);
  const heap = [{i: xs.indexOf(a.x), j: ys.indexOf(a.y), dir: -1, cost: 0, score: 0, prev: null}];
  while (heap.length) {
    const n = heapPop(heap);
    if (n.i === goalI && n.j === goalJ) {
      const result = [];
      for (let step = n; step; step = step.prev) result.unshift([xs[step.i], ys[step.j]]);
      return result;
    }
    if (n.dir >= 0 && n.cost > best[(n.j * cols + n.i) * 2 + n.dir]) continue;
    for (let move = 0; move < 4; move++) {
      const dir = move >> 1, back = move & 1, i = n.i + (dir ? 0 : back ? -1 : 1), j = n.j + (dir ? back ? -1 : 1 : 0);
      if (i < 0 || j < 0 || i >= cols || j >= rows) continue;
      const si = Math.min(i, n.i), sj = Math.min(j, n.j);
      if ((dir ? down : right)[sj * cols + si]) continue;
      const crossings = dir ? crossDown[si * (rows - 1) + sj] : crossRight[sj * (cols - 1) + si];
      const cell = sj * cols + si, length = Math.abs(xs[i] - xs[n.i]) + Math.abs(ys[j] - ys[n.j]);
      if (exact) full[dir][cell] = (dir ? tightDown[si * (rows - 1) + sj] : tightRight[sj * (cols - 1) + si]) ? 2 : 1;
      else if (!full[dir][cell]) full[dir][cell] = (dir ? crowded(false, xs[i], ys[sj], ys[sj + 1], boxes, laid.v, width) : crowded(true, ys[j], xs[si], xs[si + 1], boxes, laid.h, height)) ? 2 : 1;
      // Außen um die ganze Platte läuft eine Leitung nur, wenn innen kein Weg frei ist.
      const edge = dir ? xs[i] <= rim || xs[i] >= width - 20 : ys[j] <= 20 || ys[j] >= height - 16;
      const cost = n.cost + length * ((full[dir][cell] === 2 ? 1 + (exact ? 12 : COST.crowded) : 1) + (edge ? COST.edge : 0)) + crossings * crossing + (n.dir >= 0 && n.dir !== dir ? COST.bend : 0);
      const key = (j * cols + i) * 2 + dir;
      if (best[key] <= cost) continue;
      best[key] = cost;
      heapPush(heap, {i, j, dir, cost, score: cost + Math.abs(xs[i] - b.x) + Math.abs(ys[j] - b.y), prev: n});
    }
  }
  return [];
}

const side = (ax, ay, bx, by, x, y) => { const d = (bx - ax) * (y - ay) - (by - ay) * (x - ax); return d > .01 ? 1 : d < -.01 ? -1 : 0; };
// Zahl der echten Kreuzungen zweier Leitungen. Berührungen und gemeinsamer Verlauf zählen nicht.
export function crossings(p, q) {
  let count = 0;
  for (let i = 1; i < p.length; i++) for (let j = 1; j < q.length; j++) {
    const [ax, ay] = p[i - 1], [bx, by] = p[i], [cx, cy] = q[j - 1], [dx, dy] = q[j];
    if (Math.max(ax, bx) < Math.min(cx, dx) || Math.max(cx, dx) < Math.min(ax, bx) || Math.max(ay, by) < Math.min(cy, dy) || Math.max(cy, dy) < Math.min(ay, by)) continue;
    if (side(ax, ay, bx, by, cx, cy) * side(ax, ay, bx, by, dx, dy) < 0 && side(cx, cy, dx, dy, ax, ay) * side(cx, cy, dx, dy, bx, by) < 0) count++;
  }
  return count;
}

export const routeCost = (points, others, crossing = COST.crossing) => {
  let cost = Math.max(0, points.length - 2) * COST.bend;
  for (let i = 1; i < points.length; i++) cost += Math.abs(points[i][0] - points[i - 1][0]) + Math.abs(points[i][1] - points[i - 1][1]);
  for (const other of others) if (other !== points) cost += crossings(points, other) * crossing;
  return cost;
};

// Unruhe des ganzen Bildes: Länge, Bögen, Kreuzungen und Strecken, auf denen Leitungen aufeinanderliegen.
export function layoutScore(routes, tightCost = 4) {
  const {h, v} = lines(routes);
  let score = routes.reduce((sum, points, i) => sum + (points.length ? routeCost(points, routes.slice(0, i)) : 5000), 0);
  for (const list of [h, v]) list.sort((p, q) => p[0] - q[0]).forEach(([p, a, b], i) => {
    for (let k = i + 1; k < list.length && list[k][0] - p < GAP; k++) score += Math.max(0, Math.min(b, list[k][2]) - Math.max(a, list[k][1]) - 12) * tightCost;
  });
  return score;
}

// Reihenfolge der Bahnen in einem Bündel, bei der sich seine Leitungen am seltensten kreuzen.
// at(id, lage) liefert die Leitung so, als läge ihr Abschnitt um lage neben der Bündelmitte.
export function orderLanes(ids, at) {
  const cost = new Map(), low = new Map(ids.map(id => [id, at(id, -5)])), high = new Map(ids.map(id => [id, at(id, 5)]));
  for (const a of ids) for (const b of ids) if (a !== b) cost.set(a + '|' + b, crossings(low.get(a), high.get(b)));
  const order = [...ids];
  for (let pass = 0, changed = true; changed && pass < ids.length; pass++) {
    changed = false;
    for (let from = 0; from < order.length; from++) {
      // Eine Leitung an jede andere Stelle schieben und die beste behalten.
      let gain = 0, best = from;
      for (const step of [-1, 1]) for (let to = from + step, sum = 0; to >= 0 && to < order.length; to += step) {
        const a = order[from], b = order[to];
        sum += step > 0 ? cost.get(a + '|' + b) - cost.get(b + '|' + a) : cost.get(b + '|' + a) - cost.get(a + '|' + b);
        if (sum > gain) { gain = sum; best = to; }
      }
      if (best !== from) { order.splice(best, 0, order.splice(from, 1)[0]); changed = true; }
    }
  }
  return order;
}
