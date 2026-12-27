import { LoopEase } from "./ease";
import { enableInstallation } from "./install";
import { Slowdown } from "./slowdown";
import { StrokeAnchor } from "./motion";
import { Simulator, examples } from "./simulator";
import { Handy } from "./ble";
import { motorLevel, chargeLevel, motorReading } from "./health";
import {
  at,
  record,
  smooth,
  curve,
  retime,
  clamp,
  valid,
  type Point,
} from "./motion";

declare const VERSION: string;
const el = <T extends HTMLElement = HTMLElement>(id: string) =>
  document.getElementById(id) as T;

const defaults = {
  speed: 100,
  auto: false,
  timer: 1,
  goal: 0,
  range: 100,
  lower: 0,
  compensate: true,
  top: true,
  leftHand: false,
  ease: 250,
  strength: 100,
  reduction: 70,
  floor: 0,
  gap: 3,
  script: false,
  jitter: false,
  measure: false,
};
type Key = keyof typeof defaults;
const settings = { ...defaults };
let slots: (number[] | null)[] = Array(10).fill(null);

const now = () => performance.now();
let device: Handy | Simulator | undefined,
  ready = false,
  busy = false,
  stopping = false,
  shuffle = false,
  session = 0;
let current: number[] | null = null,
  slot = -1,
  phase = 0,
  touch: Point[] | null = null,
  downAt = 0;
import { AutoRamp, connectionSpeed } from "./auto";
const windows = [
  [5, 15],
  [15, 45],
  [30, 90],
];
const goals = [25, 50, 75];
const slowdown = new Slowdown();
let suppressedAuto = false,
  commanded = 0.5;
const finishing = () => slowdown.mode === "finishing";
const clock = () => (device instanceof Simulator ? device.sessionTime : now());
function showSpeed(v: number) {
  if (v === speed) return;
  speed = v;

  timing();
}
function slow(finish: boolean) {
  if (
    !device?.active ||
    !current ||
    touch ||
    dragging ||
    busy ||
    stopping ||
    finishing()
  )
    return;
  suppressedAuto = true;

  ramp();
  if (finish) {
    shuffle = false;
    slowdown.finish(clock(), speed, commanded);
  } else if (slowdown.mode === "idle") {
    const [low, high] = windows[settings.timer];
    slowdown.arm(clock(), speed, low, high, goals[settings.goal]);
  } else {
    showSpeed(slowdown.original);
    slowdown.cancel();
  }
  update();
}

const autoRamp = new AutoRamp();
let speed = 100,
  dragging = false;
let processed: Point[] = [],
  lastTime = 0,
  preview: Point[] = [],
  timeline: { t: number; phase: number; slot: number; loop: number[] }[] = [];
const smoothed = new WeakMap<number[], number[]>();
let savedSuppression = false;
let simulating = false,
  frozen = false;
const savedSlots = slots;
let temporary: number[] | null = null,
  savedTemporary: number[] | null = null;

const limitMs = 60000;

let savedSettings = { ...settings };
const storageKey = "handy2-looper.web.1";

let label = "Offline",
  notice = "",
  playbackEpoch = 1;
let names = Array<string>(10).fill("");
const savedNames = names;
const bounds: Partial<Record<Key, [number, number]>> = {
  speed: [25, 200],
  timer: [0, 2],
  goal: [0, 2],
  range: [50, 100],
  lower: [0, 50],
  ease: [0, 500],
  strength: [0, 100],
  reduction: [0, 200],
  floor: [0, 20],
  gap: [0, 27],
};
function status(text: string) {
  label = text;
  update();
}
function warn(text: string) {
  notice = text;
  update();
}
function save() {
  if (simulating) return;
  try {
    localStorage.setItem(
      storageKey,
      JSON.stringify({ settings, slots, names }),
    );
  } catch {
    warn("Storage unavailable. Changes are temporary.");
  }
}
try {
  const data = JSON.parse(localStorage.getItem(storageKey) || "{}");
  for (const key of Object.keys(settings) as Key[]) {
    const v = data.settings?.[key],
      limit = bounds[key];
    if (
      limit
        ? Number.isInteger(v) && v >= limit[0] && v <= limit[1]
        : typeof v === "boolean"
    )
      Object.assign(settings, { [key]: v });
  }
  if (
    !Number.isInteger(data.settings?.lower) ||
    settings.lower + settings.range > 100
  )
    settings.lower = settings.top ? 100 - settings.range : 0;
  for (let i = 0; i < 10; i++)
    if (valid(data.slots?.[i])) {
      slots[i] = data.slots[i];
      if (typeof data.names?.[i] === "string")
        names[i] = data.names[i].slice(0, 24);
    }
} catch {
  notice = "Could not read local recordings.";
}
function effective() {
  return settings.compensate
    ? Math.min(200, Math.round((speed * 100) / settings.range))
    : speed;
}
function ramp() {
  autoRamp.reset();
}
function resetConnectionSpeed() {
  ramp();
  speed = connectionSpeed(settings.speed, settings.auto && !suppressedAuto);
}
const gap = (i: number) => (i < 10 ? 20 * (i + 1) : 200 + (i - 9) * 100);
const waves = new WeakMap<number[], number[]>();
function library() {
  return slots.map((a, i) => {
    if (!a) return null;
    let wave = waves.get(a);
    if (!wave) {
      wave = Array.from(
        { length: 56 },
        (_, j) => a[Math.round((j * (a.length - 1)) / 55)],
      );
      waves.set(a, wave);
    }
    return { wave, name: names[i], duration: (a.length - 1) * 20 };
  });
}
let dirty = true;
function update() {
  dirty = true;
}
const bridge = window as unknown as {
  receive: (frame: object) => void;
  Preview: { post: (action: string, json: string, epoch: string) => void };
};
const tourKey = "handy2-looper.tour";
let tourSeen = false;
try {
  tourSeen = localStorage.getItem(tourKey) === "seen";
} catch {
  // The tour also works when storage is disabled.
}

function publish() {
  const d = device,
    active = !!d?.active;
  const charge = d?.charge ?? NaN,
    temp = d?.motorTemperature ?? NaN;
  const mode = slowdown.mode;
  const end = d?.sent.at(-1);
  const to = end
    ? Math.max(
        end.t,
        d instanceof Simulator
          ? d.elapsed
          : d?.active && d.origin
            ? now() - d.origin
            : 0,
      )
    : 0;
  const trace = (a: Point[] = []) => a.map((p) => [to - p.t, p.y / 100]);
  const color = (s: string) =>
    s === "Critical"
      ? "#ff8989"
      : s === "Warning"
        ? "#ffcd78"
        : s === "Normal"
          ? "#87e4c0"
          : "#b0c1db";
  el("battery").style.color = color(chargeLevel(charge));
  el("temp").style.color = color(motorLevel(temp));
  bridge.receive({
    frozen,
    simDelay: d instanceof Simulator ? d.delay : 120,
    session: String(playbackEpoch),
    phase: frozen && active ? "Frozen" : label,
    alert: notice,
    connected: !!d && ready,
    sim: simulating,
    ready: ready && !busy && !stopping,
    active: active || busy,
    canSim: !device && !busy && !stopping && !notice.includes("NOT confirmed"),
    canPlay:
      ready &&
      !active &&
      !stopping &&
      !busy &&
      !!(current || slots.some(Boolean)),
    recording: !!touch,
    remaining: touch
      ? Math.max(0, Math.ceil((limitMs - now() + downAt) / 1000))
      : 60,
    slot: slot >= 0 ? slot : !current && !touch ? preferredSlot() : -1,
    temporary: !!temporary,
    prepared: slots.map(Boolean),
    library: dirty ? library() : undefined,
    mode: mode[0].toUpperCase() + mode.slice(1),
    shuffle,
    measure: settings.measure,
    targets: trace(d?.sent),
    feedback: trace(d?.measured),
    low: settings.lower,
    high: settings.lower + settings.range,
    tourSeen,
    left: settings.leftHand,
    delay: settings.timer,
    goal: settings.goal,
    speed,
    effective: effective(),
    compensate: settings.compensate,
    auto: settings.auto && !suppressedAuto,
    minimum: settings.floor,
    ease: settings.ease,
    pausing: ease.pausing,
    smooth: settings.strength,
    reduce: settings.reduction / 100,
    gap: settings.gap,
    script: settings.script,
    jitter: settings.jitter,
    editable: !!d?.supportsOptions && ready && !active && !busy && !stopping,
    battery: Number.isFinite(charge) ? charge + "%" : "—",
    temp: Number.isFinite(temp) ? motorReading(temp) : "—",
    firmware: d?.firmware,
  });
  dirty = false;
}

const selectionKey = storageKey + ".lastSlot";
let lastSlot = -1;
try {
  lastSlot = Number(localStorage.getItem(selectionKey) ?? -1);
} catch {}
function rememberSlot(i: number) {
  if (simulating || i < 0 || !slots[i] || lastSlot === i) return;
  lastSlot = i;
  try {
    localStorage.setItem(selectionKey, String(i));
  } catch {
    warn("Could not save slot selection");
  }
}
function preferredSlot() {
  return !simulating && slots[lastSlot] ? lastSlot : slots.findIndex(Boolean);
}

function prepare() {
  if (!current) return;
  let filtered = smoothed.get(current);
  if (!filtered) {
    filtered = smooth(current);
    smoothed.set(current, filtered);
  }
  preview = curve(current, filtered, settings.strength, settings.reduction);
  timing();
}
function timing() {
  processed = retime(preview, settings.floor, effective(), settings.range);
}
function choose() {
  const available = slots.map((a, i) => (a ? i : -1)).filter((i) => i >= 0);
  const choices =
    available.length > 1 ? available.filter((i) => i !== slot) : available;
  return choices[Math.floor(Math.random() * choices.length)];
}
const ease = new LoopEase();
let anchor = new StrokeAnchor();
function sample(t: number, sourceTime = now(), position = commanded) {
  const elapsed = t - lastTime;
  lastTime = t;
  const span = settings.range / 100;
  let y = 0;
  if (touch) {
    if (now() - downAt >= limitMs) queueMicrotask(() => finishRecording(true));
    y = at(touch, sourceTime - downAt);
  } else if (current) {
    phase += (elapsed * effective() * ease.rate(t)) / 100;
    const duration = processed.at(-1)!.t;
    if (phase >= duration) {
      phase %= duration;
      if (shuffle && !ease.pausing) {
        const i = choose();
        if (slots[i]) {
          slot = i;
          current = slots[i];
          rememberSlot(i);
          prepare();
          update();
        } else shuffle = false;
      }
    }
    y = at(processed, phase);
    timeline.push({ t, phase, slot, loop: current! });
    if (timeline.length > 180) timeline.shift();
  } else throw Error("No loop");
  commanded = slowdown.position(
    clock(),
    anchor.offset(span, settings.top, position, settings.lower / 100) +
      span * y,
  );
  return commanded;
}
function start() {
  const d = device;
  if (!d || !ready || stopping || busy || document.hidden) return;
  warn("");
  lastTime = 0;
  anchor = new StrokeAnchor();
  timeline = [];
  const token = ++session;
  status(touch ? "Recording" : "Playing");
  void d
    .run(
      sample,
      () => (touch ? Math.min(160, gap(settings.gap)) : gap(settings.gap)),
      () => settings.measure,
      { script: settings.script, jitter: settings.jitter },
    )
    .catch((e) => {
      if (session === token) void fault(String(e));
    });
  update();
}
function begin(a: number[], i: number, random: boolean, resume = false) {
  if (!ready || busy || stopping || touch || document.hidden || finishing())
    return;

  ease.begin(0, device?.active ? 0 : settings.ease);
  current = a;
  rememberSlot(i);
  slot = i;
  shuffle = random;
  if (!resume) phase = 0;
  prepare();
  start();
}

function drop() {
  ease.begin(0, 0);
  playbackEpoch++;
  slowdown.cancel();
  device?.close();
  device = undefined;
  ready = false;
  busy = false;
  stopping = false;
  current = null;
  slot = -1;
  shuffle = false;
  phase = 0;
  touch = null;

  session++;
  update();
}
async function stop(disconnect = false, message = "") {
  ease.begin(0, 0);
  playbackEpoch++;
  dragging = false;
  const d = device;
  if (!d) return;
  if (stopping) {
    if (message) {
      warn("Stop NOT confirmed. Use physical Stop. " + message);
      drop();
      status("Fault");
    }
    return;
  }
  const running = d.active;
  frozen = false;

  slowdown.cancel();
  ramp();
  stopping = true;
  session++;
  if (touch) {
    touch = null;

    current = null;
    slot = -1;
    shuffle = false;
  }
  if (running && current && d.origin) {
    const p = timeline
      .slice()
      .reverse()
      .find((p) => p.t <= now() - d.origin);
    if (p) {
      current = p.loop;
      slot = p.slot;
      phase = p.phase;
    }
  }
  status("Stopping");
  const stoppingNow = d.stop();
  update();
  try {
    await stoppingNow;
  } catch {
    message = "Stop NOT confirmed. Use physical Stop immediately. " + message;
    disconnect = true;
  }
  if (d !== device) return;
  stopping = false;
  if (disconnect || message || !ready) drop();
  status(message ? "Fault" : !ready ? "Offline" : current ? "Paused" : "Ready");
  if (message) warn(message);
  update();
}
function fault(msg: string) {
  return stop(true, msg + " · Reconnect manually.");
}
async function toggleSimulation() {
  if (busy || stopping) return;
  if (device && !simulating) {
    warn("Disconnect and confirm Stop before trying the simulator.");
    return;
  }
  if (device) await stop(true);
  if (
    device ||
    (label === "Fault" && !simulating && notice.includes("NOT confirmed"))
  )
    return;
  if (simulating) {
    simulating = false;
    names = savedNames;
    temporary = savedTemporary;
    suppressedAuto = savedSuppression;
    slots = savedSlots;
    Object.assign(settings, savedSettings);

    resetConnectionSpeed();
    warn("");
    status("Offline");
    update();
    return;
  }
  savedSuppression = suppressedAuto;
  savedSettings = { ...settings };
  savedTemporary = temporary;
  temporary = null;
  simulating = true;
  playbackEpoch++;
  names = Array(10).fill("");
  Object.assign(settings, defaults);
  suppressedAuto = false;
  settings.measure = true;
  frozen = false;
  slots = Array(10).fill(null);
  const sim = (device = new Simulator());
  sim.onLoss = (message) => {
    if (device === sim) void fault(message);
  };
  sim.delay = 120;

  resetConnectionSpeed();
  ready = true;
  warn("Simulation only · No Bluetooth");
  status("Ready");
  update();
}

async function connect() {
  if (simulating) {
    await toggleSimulation();
    return;
  }
  if (device) {
    await stop(true);
    return;
  }
  if (!isSecureContext || !navigator.bluetooth) {
    warn("Use a browser with Web Bluetooth on HTTPS.");
    return;
  }
  busy = true;
  warn("");
  status("Connecting");
  update();
  const d = (device = new Handy());
  d.onLoss = (message) => {
    if (device === d) void fault(message);
  };
  try {
    await d.connect((stage) => {
      if (device === d && stage === "Retrying capability read")
        status("Retrying");
    });
    if (d !== device) {
      d.close();
      return;
    }
    if (device !== d || document.hidden) {
      d.close();
      if (device === d) drop();
      return;
    }
    resetConnectionSpeed();
    playbackEpoch++;
    ready = true;
    busy = false;
    status("Ready");
    update();
  } catch (e) {
    if (d === device) {
      drop();
      status("Offline");
      warn(String(e));
    } else d.close();
  }
}

function play() {
  if (device?.active) return;
  if (current) begin(current, slot, shuffle, true);
  else {
    const i = preferredSlot();
    if (slots[i]) begin(slots[i], i, false);
  }
}
function toggleShuffle() {
  if (finishing()) return;
  if (device?.active) {
    if (!touch) shuffle = !shuffle;
    update();
    return;
  }
  const i = choose();
  if (slots[i]) begin(slots[i], i, true);
}

function input(y: number) {
  if (!touch || !Number.isFinite(y)) return;
  const t = Math.max(0, Math.round(now() - downAt));
  if (!touch.length || t > touch.at(-1)!.t)
    touch.push({ t: touch.length ? t : 0, y: clamp(y) });
}
const controls: Record<string, Key> = {
  speed: "speed",
  auto: "auto",
  delay: "timer",
  goal: "goal",
  left: "leftHand",
  ease: "ease",
  smooth: "strength",
  reduce: "reduction",
  minimum: "floor",
  gap: "gap",
  script: "script",
  jitter: "jitter",
  overlay: "measure",
  compensate: "compensate",
};
function dispatch(action: string, args: unknown[], epoch: string) {
  if (action === "pause") {
    if (
      epoch !== String(playbackEpoch) ||
      !current ||
      !device?.active ||
      touch ||
      busy ||
      stopping ||
      document.hidden ||
      finishing() ||
      frozen ||
      !settings.ease ||
      ease.pausing
    )
      void stop();
    else ease.pause(lastTime, settings.ease);
    return;
  }
  if (action === "stop") {
    void stop();
    return;
  }
  if (epoch !== String(playbackEpoch) || stopping || document.hidden) return;
  const i = Number(args[0]);
  if (action === "disconnect") {
    void stop(true);
    return;
  }
  if (
    busy ||
    (ease.pausing && action !== "speedEnd" && action !== "simulation")
  )
    return;
  if (action === "simulation") {
    void toggleSimulation();
    return;
  }
  if (action === "connect") {
    if (!device) void connect();
    return;
  }
  if (action === "tourSeen") {
    tourSeen = true;
    try {
      localStorage.setItem(tourKey, "seen");
    } catch {
      // Remember the choice for this tab only.
    }
    return;
  }
  if (action === "rename" || action === "clear") {
    if (!Number.isInteger(i) || !slots[i] || touch) return;
    if (action === "rename") names[i] = String(args[1]).trim().slice(0, 24);
    else {
      if (device?.active && i === slot) return;
      if (current === slots[i]) {
        current = null;
        slot = -1;
        phase = 0;
        if (ready) status("Ready");
      }
      slots[i] = null;
      names[i] = "";
    }
    save();
    update();
    return;
  }
  if (action === "save" && !touch && temporary) {
    const free = slots.indexOf(null);
    if (free >= 0) {
      slots[free] = temporary;
      if (current === temporary) {
        slot = free;
        rememberSlot(free);
      }
      temporary = null;
      save();
      update();
    }
    return;
  }
  if (action === "speedEnd") {
    dragging = false;
    ramp();
    return;
  }
  if (finishing()) return;
  if (action === "speedStart") {
    dragging = true;
    slowdown.cancel();
    ramp();
    return;
  }
  if (action === "limits") {
    const high = Number(args[1]);
    if (
      touch ||
      !Number.isInteger(i) ||
      !Number.isInteger(high) ||
      i < 0 ||
      high > 100 ||
      high - i < 50
    )
      return;
    settings.lower = i;
    settings.range = high - i;
    settings.top = high === 100;
    timing();
    save();
    return;
  }
  const key = controls[action];
  if (key) {
    if (
      (key === "script" || key === "jitter") &&
      (!ready || !device?.supportsOptions || device.active)
    )
      return;
    if (touch && (key === "leftHand" || key === "compensate")) return;
    const limit = bounds[key];
    if (
      limit
        ? !Number.isInteger(i) || i < limit[0] || i > limit[1]
        : typeof args[0] !== "boolean"
    )
      return;
    if (key === "speed" || key === "auto") {
      slowdown.cancel();
      ramp();
    }
    if (key === "auto") {
      suppressedAuto = false;
      settings.speed = speed;
    }
    if (key === "speed") speed = i;
    Object.assign(settings, { [key]: args[0] });
    if (key === "strength" || key === "reduction") prepare();
    else timing();
    save();
    return;
  }
  if (!ready || !device) return;
  if (device instanceof Simulator && !touch) {
    if (action === "simDelay" && i >= 0 && i <= 600) device.delay = i;
    if (action === "freeze" && device.active) frozen = !frozen;
    if (action === "step" && frozen) device.advance(20);
    if (action === "hot") device.heat();
    if (action === "lost") device.fail("Bluetooth disconnected");
    if (action === "sweep" || action === "hold" || action === "turn")
      begin(examples[action], -1, false);
  }
  if (action === "move") {
    input(i);
    return;
  }
  if (action === "lift") {
    finishRecording(now() - downAt >= limitMs);
    return;
  }
  if (touch) return;
  switch (action) {
    case "start":
      if (temporary || !Number.isFinite(i)) return;
      slowdown.cancel();
      frozen = false;

      current = null;
      slot = -1;
      shuffle = false;
      touch = [];
      downAt = now();
      input(i);
      start();
      break;
    case "slot":
      if (slots[i]) begin(slots[i], i, false);
      break;
    case "play":
      play();
      break;
    case "shuffle":
      toggleShuffle();
      break;
    case "edge":
      slow(false);
      break;
    case "finish":
      slow(true);
      break;
  }
}
bridge.Preview = {
  post(action, json, epoch) {
    try {
      dispatch(action, JSON.parse(json), epoch);
    } catch (error) {
      void fault(String(error));
    }
    queueMicrotask(publish);
  },
};

function finishRecording(atLimit: boolean) {
  if (!touch) return;

  try {
    current = record(
      touch,
      atLimit ? limitMs : Math.min(limitMs, now() - downAt),
    );
    touch = null;
    ease.begin(lastTime, settings.ease);
    phase = 0;
    slot = slots.indexOf(null);
    if (slot >= 0) {
      slots[slot] = current;
      rememberSlot(slot);
      save();
    } else temporary = current;
    if (atLimit) {
      timeline = [];
      void stop();
      return;
    }
    prepare();
    status("Playing");
    update();
  } catch (e) {
    void fault(String(e));
  }
}

document.addEventListener("keydown", (e) => {
  if (e.key === "Escape") void stop();
});
document.addEventListener("visibilitychange", () => {
  if (document.hidden) void stop();
});
window.addEventListener("pagehide", () => void stop(true));
let checking = false;
setInterval(async () => {
  const d = device;
  if (!d || !ready || busy || stopping || checking) return;
  if (d.active) {
    if (!Number.isFinite(d.motorTemperature))
      void fault("Motor temperature stale");
    return;
  }
  checking = true;
  try {
    await d.refresh();
  } catch (e) {
    if (d === device && !d.active && !stopping) void fault(String(e));
  } finally {
    checking = false;
  }
}, 350);

let lastFrame = 0;
function frame(t: number) {
  if (t - lastFrame > 30) {
    if (device instanceof Simulator && !frozen && device.active)
      device.advance(Math.min(500, t - lastFrame));
    lastFrame = t;
    if (ease.pausing && device?.active) {
      const elapsed =
        device instanceof Simulator
          ? device.elapsed
          : device.origin
            ? now() - device.origin
            : 0;
      if (ease.complete(elapsed)) void stop();
    }
    if (touch) {
      if (now() - downAt >= limitMs) finishRecording(true);
    }
    if (slowdown.mode !== "idle" && device?.active && !stopping) {
      const before = slowdown.mode;
      const time = clock();
      showSpeed(slowdown.speed(time));
      if (slowdown.complete(time)) void stop();
      else if (before !== slowdown.mode) update();
    }
    {
      const playing = !!(
        settings.auto &&
        !suppressedAuto &&
        !dragging &&
        ready &&
        device?.active &&
        current &&
        !touch &&
        !stopping &&
        !document.hidden &&
        (device instanceof Simulator || device.origin)
      );
      const v = autoRamp.advance(
        device instanceof Simulator ? device.sessionTime : t,
        speed,
        playing,
      );
      if (speed !== v) {
        speed = v;

        timing();
      }
    }

    publish();
  }
  requestAnimationFrame(frame);
}
resetConnectionSpeed();
if (!isSecureContext || !navigator.bluetooth)
  warn("Web Bluetooth unavailable. Open in a supported browser on HTTPS.");
enableInstallation(VERSION, () => !!device || busy || stopping);
publish();
requestAnimationFrame(frame);
