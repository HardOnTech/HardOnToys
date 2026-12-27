// Full-travel samples already include the selected range and anchor.
export function graphScale(height: number, percent: number, top: boolean) {
  const padding = Math.min(21, height / 3);
  const y = (position: number) =>
    padding + (1 - position) * (height - 2 * padding);
  const start = y(top ? 1 : percent / 100);
  const end = y(top ? 1 - percent / 100 : 0);
  const margin = padding * (17 / 21);
  return { y, start, end, upper: start - margin, lower: end + margin };
}

export function graphX(ageMs: number, width: number, leftHand: boolean) {
  const distance = ((width - 63) * ageMs) / 2400;
  return leftHand ? 45 + distance : width - 45 - distance;
}

export type Point = { t: number; y: number };
export const clamp = (n: number, min = 0, max = 1) =>
  Math.min(max, Math.max(min, n));
export const valid = (a: unknown): a is number[] =>
  Array.isArray(a) &&
  a.length >= 2 &&
  a.length <= 3101 &&
  a.every((v) => Number.isFinite(v) && v >= 0 && v <= 1);
export function at(p: Point[], t: number) {
  let i = 0,
    j = p.length - 1;
  if (t <= p[0].t) return p[0].y;
  if (t >= p[j].t) return p[j].y;
  while (j - i > 1) {
    let m = (i + j) >> 1;
    if (p[m].t < t) i = m;
    else j = m;
  }
  return p[i].y + ((p[j].y - p[i].y) * (t - p[i].t)) / (p[j].t - p[i].t);
}
// Android's bounded Hermite join preserves feasible endpoint velocities.
export function join(
  from: number,
  incoming: number,
  to: number,
  outgoing: number,
) {
  for (const scale of [1, 0.5, 0]) {
    const a = clamp(incoming, -10, 10) * scale,
      b = clamp(outgoing, -10, 10) * scale;
    duration: for (let d = 60; d <= 1000; d += 20) {
      let prev = from,
        v = a;
      const result: number[] = [];
      for (let t = 20; t <= d; t += 20) {
        const u = t / d,
          q = u * u,
          r = q * u;
        const value =
          (2 * r - 3 * q + 1) * from +
          (((r - 2 * q + u) * d) / 1000) * a +
          (-2 * r + 3 * q) * to +
          (((r - q) * d) / 1000) * b;
        const next = (value - prev) * 50;
        if (
          value < 0 ||
          value > 1 ||
          Math.abs(next) > 10 ||
          Math.abs(next - v) > 5
        )
          continue duration;
        result.push(value);
        v = next;
        prev = value;
      }
      if (Math.abs(b - v) <= 5) return result;
    }
  }
  throw Error("Unable to join loop");
}
export function record(points: Point[], duration: number) {
  if (!points.length || duration < 0 || duration > 60000)
    throw Error("Recording limit reached");
  const a = Array.from(
    { length: Math.max(1, Math.ceil(duration / 20)) + 1 },
    (_, i) => at(points, i * 20),
  );
  const n = a.length - 1;
  return a.concat(join(a[n], (a[n] - a[n - 1]) * 50, a[0], (a[1] - a[0]) * 50));
}
function median(values: number[]) {
  const a = values.slice().sort((x, y) => x - y),
    i = a.length >> 1;
  return a.length % 2 ? a[i] : (a[i - 1] + a[i]) / 2;
}
function flatten(a: number[]) {
  const clusters: { start: number; end: number; levels: number[] }[] = [];
  for (let i = 0; i + 11 <= a.length; i++) {
    const w = a.slice(i, i + 11);
    if (
      Math.max(...w) - Math.min(...w) > 0.035 ||
      Math.abs(w.reduce((s, v, j) => s + (j - 5) * v, 0) / 2.2) > 0.1
    )
      continue;
    const level = median(w),
      last = clusters.at(-1);
    if (
      last &&
      i <= last.end &&
      Math.abs(
        level -
          (last.levels[last.levels.length >> 1] +
            last.levels[(last.levels.length - 1) >> 1]) /
            2,
      ) <= 0.02
    ) {
      last.end = i + 11;
      let l = 0,
        h = last.levels.length;
      while (l < h) {
        const mid = (l + h) >> 1;
        if (last.levels[mid] < level) l = mid + 1;
        else h = mid;
      }
      last.levels.splice(l, 0, level);
    } else clusters.push({ start: i, end: i + 11, levels: [level] });
  }
  const base = a.slice();
  let prev = 0;
  for (let { start, end } of clusters) {
    const level = median(base.slice(start, end));
    while (start > 0 && Math.abs(base[start - 1] - level) <= 0.05) start--;
    while (end < a.length && Math.abs(base[end] - level) <= 0.05) end++;
    start = Math.max(start, prev);
    if (end - start < 11) continue;
    prev = end;
    const fade = Math.min(5, Math.floor((end - start) / 3));
    for (let i = start; i < end; i++) {
      let w = Math.min(1, (i - start) / fade, (end - 1 - i) / fade);
      w = w * w * (3 - 2 * w);
      a[i] = base[i] * (1 - w) + level * w;
    }
  }
}
export function smooth(raw: number[]) {
  if (!valid(raw)) throw Error("Invalid loop");
  const n = raw.length - 1;
  if (n === 1) return raw.slice();
  let estimate = raw.slice(0, n),
    next = estimate.slice(),
    momentum = 1;
  const x = estimate.slice(),
    c = x.slice(),
    min = Math.min(...x),
    max = Math.max(...x);
  for (let step = 0; step < 400; step++) {
    for (let i = 0; i < n; i++)
      c[i] = x[(i + 1) % n] - 2 * x[i] + x[(i + n - 1) % n];
    const m = (1 + Math.sqrt(1 + 4 * momentum * momentum)) / 2;
    for (let i = 0; i < n; i++) {
      const gradient =
        c[(i + 1) % n] - 2 * c[i] + c[(i + n - 1) % n] + 0.1 * (x[i] - raw[i]);
      next[i] = clamp(
        x[i] - gradient / 16.1,
        Math.max(min, raw[i] - 0.02),
        Math.min(max, raw[i] + 0.02),
      );
      x[i] = next[i] + ((momentum - 1) / m) * (next[i] - estimate[i]);
    }
    [estimate, next] = [next, estimate];
    momentum = m;
  }
  flatten(estimate);
  return [...estimate, estimate[0]];
}
export function simplify(p: Point[], hundredths: number) {
  if (!hundredths) return p;
  const keep = new Set([0, p.length - 1]),
    pending = [[0, p.length - 1]];
  while (pending.length) {
    const [a, b] = pending.pop()!;
    let worst = hundredths / 10000,
      split = -1;
    for (let i = a + 1; i < b; i++) {
      const f = (p[i].t - p[a].t) / (p[b].t - p[a].t);
      const e = Math.abs(p[i].y - (p[a].y + f * (p[b].y - p[a].y)));
      if (e > worst) {
        split = i;
        worst = e;
      }
    }
    if (split > 0) {
      keep.add(split);
      pending.push([a, split], [split, b]);
    }
  }
  return p.filter((_, i) => keep.has(i));
}
export function retime(
  p: Point[],
  floor: number,
  speed: number,
  range: number,
) {
  if (!floor) return p;
  const out = p.map((v) => ({ ...v })),
    frame = Math.ceil(speed * 0.2),
    limit = (10 * range * speed) / floor;
  const direction = (i: number) =>
    Math.abs(p[i].y - p[i - 1].y) < 1e-10 ? 0 : Math.sign(p[i].y - p[i - 1].y);
  for (let i = 0; i + 1 < p.length; ) {
    let j = i + 1;
    const dir = direction(j);
    while (j + 1 < p.length && direction(j + 1) === dir) j++;
    if (dir && j > i + 1) {
      const delta = [];
      let shorter = 0,
        longer = 0;
      for (let k = i + 1; k <= j; k++) {
        const dt = p[k].t - p[k - 1].t;
        const d =
          Math.max(Math.min(frame, dt), Math.abs(p[k].y - p[k - 1].y) * limit) -
          dt;
        delta.push(d);
        if (d < 0) shorter -= d;
        else longer += d;
      }
      const move = Math.min(shorter, longer);
      let shift = 0;
      if (move)
        for (let k = i + 1; k < j; k++) {
          const d = delta[k - i - 1];
          shift += d * (move / (d < 0 ? shorter : longer));
          out[k].t += Math.round(shift);
        }
    }
    i = j;
  }
  return out;
}
export function curve(
  raw: number[],
  filtered: number[],
  amount: number,
  reduction: number,
) {
  return simplify(
    raw.map((y, i) => ({
      t: i * 20,
      y: y + ((filtered[i] - y) * amount) / 100,
    })),
    reduction,
  );
}
// Only collapse straight sections. A reversal or the start/end of a hold is a boundary.
export function targets(p: Point[], gap: number) {
  if (p.length < 3) return p;
  const out = [p[0]];
  const dir = (x: number) => (Math.abs(x) <= 1e-10 ? 0 : Math.sign(x));
  let a = 0;
  for (let i = 1; i < p.length; i++) {
    const next = p[i],
      last = p[i - 1],
      prev = p[a];
    if (
      i > a + 1 &&
      (next.t - prev.t > gap ||
        dir(last.y - prev.y) !== dir(next.y - last.y) ||
        p
          .slice(a + 1, i)
          .some(
            (x) =>
              Math.abs(
                x.y -
                  (prev.y +
                    ((next.y - prev.y) * (x.t - prev.t)) / (next.t - prev.t)),
              ) > 0.0005,
          ))
    ) {
      out.push(last);
      a = i - 1;
    }
    const dt = next.t - p[a].t,
      d = Math.abs(next.y - p[a].y);
    if (
      dt >= gap ||
      i === p.length - 1 ||
      (dt >= 160 && (d <= 1e-10 || d > (0.5 * dt) / 1000))
    ) {
      out.push(next);
      a = i;
    }
  }
  return out;
}

// One step per 20 ms target, including lookahead. A reversal starts at the last offset.
export class StrokeAnchor {
  private anchor = NaN;
  private from = 0;
  private destination = NaN;
  private step = 0;
  offset(span: number, top: boolean, position: number, lower?: number) {
    const travel = 1 - span;
    if (!travel) {
      this.anchor = NaN;
      return 0;
    }
    const requested =
      lower === undefined ? (top ? 1 : 0) : clamp(lower / travel);
    if (Number.isNaN(this.anchor)) {
      this.anchor = clamp(
        requested,
        clamp((position - span) / travel),
        clamp(position / travel),
      );
      this.destination = NaN;
    }
    if (requested !== this.destination) {
      this.from = this.anchor;
      this.destination = requested;
      this.step = 0;
    }
    const t = Math.min(++this.step, 100) / 100;
    this.anchor =
      this.from + (this.destination - this.from) * t * t * (3 - 2 * t);
    return travel * this.anchor;
  }
}

// Map queued 20 ms frames back to finger history. Follow device clock updates
// gradually so a corrected BLE origin cannot skip or replay a chunk of a drag.
export class TouchClock {
  private previous?: number;
  time(target: number, available: number) {
    const next =
      this.previous === undefined
        ? target
        : clamp(target, this.previous + 19, this.previous + 21);
    this.previous = Math.min(available, next);
    return this.previous;
  }
}
