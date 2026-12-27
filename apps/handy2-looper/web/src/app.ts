import { enableInstallation } from "./install";
import { Slowdown } from "./slowdown";
import { graphScale, graphX, StrokeAnchor } from "./motion";
import { Simulator, examples } from "./simulator";
import { Handy } from "./ble";
import { motorLevel, chargeLevel, motorReading, motorStopC } from "./health";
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
import { addScrollHandle } from "./scroll";
document
  .querySelectorAll<HTMLElement>("#settingsScroll,article,#notice")
  .forEach(addScrollHandle);
declare const VERSION: string;
const el = <T extends HTMLElement = HTMLElement>(id: string) =>
  document.getElementById(id) as T;
const graph = el<HTMLCanvasElement>("graph"),
  ctx = graph.getContext("2d")!,
  help = el<HTMLDialogElement>("manual");
const defaults = {
  speed: 100,
  auto: false,
  timer: 1,
  goal: 0,
  range: 100,
  top: true,
  leftHand: false,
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
const inputs = new Map<Key, HTMLInputElement>();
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
  pointer = -1,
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
  inputs.get("speed")!.value = String(speed);
  updateTrack(inputs.get("speed")!);
  el("speedValue").textContent = (speed / 100).toFixed(2) + "×";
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
  inputs.get("auto")!.checked = false;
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
el("edge").onclick = () => slow(false);
el("finish").onclick = () => slow(true);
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
let limitReached = false;
const limitMs = 60000;
function recordingHint() {
  const free = slots.indexOf(null);
  const remaining = Math.ceil((limitMs - (now() - downAt)) / 1000);
  const destination = free < 0 ? "Temporary" : "Slot " + (free + 1);
  const hint = el("slotHint");
  const text = touch
    ? remaining <= 10
      ? destination + " · Stops in " + Math.max(0, remaining) + "s"
      : "Recording · " + destination
    : temporary
      ? free < 0
        ? "Temporary · Hold a slot to clear it"
        : "Tap + to save the temporary loop"
      : limitReached && current && !device?.active
        ? "60 s limit · Paused"
        : "Draw to save · Blue = Play · Hold to clear";
  if (hint.textContent !== text) hint.textContent = text;
  hint.classList.toggle("recording", !!touch || !!temporary);
}
let savedSettings = { ...settings };
const storageKey = "handy2-looper.web.1";
function warn(text: string) {
  el("notice").textContent = text;
}
function save() {
  if (simulating) return;
  try {
    localStorage.setItem(storageKey, JSON.stringify({ settings, slots }));
  } catch {
    warn("Storage unavailable. Changes are temporary.");
  }
}
function ramp() {
  autoRamp.reset();
}
function resetConnectionSpeed() {
  ramp();
  speed = connectionSpeed(settings.speed, settings.auto && !suppressedAuto);
  inputs.get("speed")!.value = String(speed);
  updateTrack(inputs.get("speed")!);
  el("speedValue").textContent = (speed / 100).toFixed(2) + "×";
}
function updateTrack(input: HTMLInputElement) {
  const progress =
    (input.valueAsNumber - Number(input.min)) /
    (Number(input.max) - Number(input.min));
  input.style.setProperty("--fill", `calc(15px + (100% - 30px) * ${progress})`);
}
function value(k: Key, v: number | boolean) {
  Object.assign(settings, { [k]: v });
}
const gap = (i: number) => (i < 10 ? 20 * (i + 1) : 200 + (i - 9) * 100);
function control(
  parent: string,
  k: Key,
  label: string,
  min = 0,
  max = 100,
  format = (v: number) => v + "%",
) {
  const wrap = document.createElement("label"),
    input = document.createElement("input"),
    out = document.createElement("output");
  const flag = typeof settings[k] === "boolean";
  wrap.className = flag ? "check" : "control";
  input.id = k;
  inputs.set(k, input);
  if (flag) {
    input.type = "checkbox";
    input.checked = !!settings[k];
    wrap.append(input, label);
  } else {
    input.type = "range";
    input.min = String(min);
    input.max = String(max);
    input.value = String(settings[k]);
    out.textContent = format(Number(input.value));
    out.id = k + "Value";
    wrap.append(label, out, input);
  }
  el(parent).append(wrap);
  if (k === "speed") {
    input.onpointerdown = () => {
      dragging = true;
      slowdown.cancel();
      update();
    };
    input.onlostpointercapture =
      input.onpointerup =
      input.onpointercancel =
        () => {
          dragging = false;
          ramp();
        };
  }
  input.oninput = async () => {
    if (k === "top" && (touch || finishing() || stopping)) {
      input.checked = settings.top;
      return;
    }
    if (k === "speed" || k === "auto") {
      if (finishing()) return;
      slowdown.cancel();
      if (k === "auto") suppressedAuto = false;
    }
    if (k === "script" || k === "jitter") {
      const d = device;
      if (!ready || !d?.supportsOptions || d.active || busy || stopping) {
        input.checked = !!settings[k];
        return;
      }
      // Store intent only. The next HSP setup resets both firmware options.
    }
    if (k === "leftHand" && touch) void stop();
    value(k, flag ? input.checked : input.valueAsNumber);
    if (k === "speed") speed = settings.speed;
    if (k === "auto" || k === "speed") {
      if (k === "auto" || !settings.auto) settings.speed = speed;
      ramp();
    }
    if (!flag) updateTrack(input);
    if (!flag) out.textContent = format(input.valueAsNumber);
    save();
    prepare();
    update();
  };
}
try {
  const data = JSON.parse(localStorage.getItem(storageKey) || "{}");
  for (const k of Object.keys(settings) as Key[]) {
    const v = data.settings?.[k];
    if (typeof settings[k] === "boolean" && typeof v === "boolean") value(k, v);
  }
  for (let i = 0; i < 10; i++)
    if (valid(data.slots?.[i])) slots[i] = data.slots[i];
} catch {
  warn("Could not read local recordings.");
}
control(
  "speedPanel",
  "speed",
  "Loop speed",
  25,
  200,
  (v) => (v / 100).toFixed(2) + "×",
);
control("speedPanel", "auto", "Auto");
control("basic", "leftHand", "Left-handed");
control("basic", "range", "Maximum stroke range", 50);
control("basic", "top", "Anchor at top");
control("tuning", "strength", "Smoothing strength");
control(
  "tuning",
  "reduction",
  "Point reduction",
  0,
  200,
  (v) => (v / 100).toFixed(2) + "%",
);
control("tuning", "floor", "Minimum loop speed", 0, 20, (v) =>
  v ? v + "%/s" : "Off",
);
control(
  "tuning",
  "gap",
  "Bluetooth max interval",
  0,
  27,
  (v) => gap(v) + " ms",
);
control("tuning", "script", "Script speed");
control("tuning", "jitter", "Jitter filter");
control("tuning", "measure", "Measured position");
control(
  "tuning",
  "timer",
  "Edging delay",
  0,
  2,
  (v) => windows[v].join("–") + " s",
);
control("tuning", "goal", "Edging target", 0, 2, (v) => goals[v] + "%");
try {
  const old = JSON.parse(localStorage.getItem(storageKey) || "{}").settings;
  for (const [k, input] of inputs)
    if (input.type === "range" && Number.isInteger(old?.[k])) {
      input.value = String(old[k]);
      value(k, input.valueAsNumber);
    }
} catch {}
resetConnectionSpeed();
for (const [k, input] of inputs)
  if (input.type === "range") {
    updateTrack(input);
    const v = input.valueAsNumber;
    el(k + "Value").textContent =
      k === "timer"
        ? windows[v].join("–") + " s"
        : k === "goal"
          ? goals[v] + "%"
          : k === "gap"
            ? gap(v) + " ms"
            : k === "floor"
              ? v
                ? v + "%/s"
                : "Off"
              : k === "speed"
                ? (v / 100).toFixed(2) + "×"
                : k === "reduction"
                  ? (v / 100).toFixed(2) + "%"
                  : v + "%";
  }
const buttons = slots.map((_, i) => {
  const btn = document.createElement("button");
  btn.innerHTML = `<span></span><svg viewBox="-8 -8 16 16" aria-hidden="true">
    <path class="disk" d="M-6-6H3L6-3V6H-6Z M-3-6V-2H2V-6 M-3 6V1H3V6"/>
    <path class="triangle" d="M-5-7L7 0L-5 7Z"/>
    <circle class="record-dot" r="6"/>
    <path class="trash" d="M-6-4H6 M-2-6.5H2 M-5-4L-4 6H4L5-4 M-1.5-1.5V3 M1.5-1.5V3"/>
  </svg>`.replace(/>\s+</g, "><");
  el("slots").append(btn);
  let timer = 0,
    preview = 0,
    held = false;
  function cancelHold() {
    clearTimeout(timer);
    clearTimeout(preview);
    delete btn.dataset.clearing;
  }
  btn.oncontextmenu = (e) => e.preventDefault();
  btn.onpointerdown = (event) => {
    if (!event.isPrimary || event.button !== 0) return;
    cancelHold();
    held = false;
    if (!slots[i] || touch) return;
    const candidate = slots[i];
    preview = window.setTimeout(() => {
      if (btn.disabled || !slots[i] || slots[i] !== candidate) return;
      held = true;
      btn.dataset.clearing = "true";
    }, 250);
    timer = window.setTimeout(() => {
      const confirmed =
        btn.dataset.clearing === "true" &&
        !btn.disabled &&
        !document.hidden &&
        slots[i] === candidate &&
        !touch;
      cancelHold();
      if (!confirmed) return;
      slots[i] = null;
      save();
      update();
    }, 1600);
  };
  btn.onpointerup = btn.onpointercancel = btn.onpointerleave = cancelHold;
  window.addEventListener("blur", cancelHold);
  document.addEventListener("visibilitychange", cancelHold);
  btn.onclick = (e) => {
    if (held && e.detail) {
      held = false;
      return;
    }
    if (!slots[i] && temporary && !touch) {
      slots[i] = temporary;
      if (current === temporary) {
        slot = i;
        rememberSlot(i);
      }
      temporary = null;
      save();
      update();
      return;
    }
    if (slots[i]) begin(slots[i], i, false);
  };
  return btn;
});
function status(text: string) {
  el("status").textContent = text;
  el("status").style.color =
    text === "Fault"
      ? "#ff8b89"
      : text === "Paused"
        ? "#ffcd78"
        : text === "Offline"
          ? "#aabbd4"
          : "";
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
function update() {
  recordingHint();
  document.body.classList.toggle("left", settings.leftHand);
  el<HTMLButtonElement>("simulate").disabled =
    busy || stopping || (!!device && !simulating);
  el("simulate").textContent = simulating ? "Exit simulator" : "Try simulator";
  el("lab").hidden = !simulating;
  document.body.classList.toggle("sim", simulating);
  const active = !!device?.active;
  const canSlow =
    active &&
    !!current &&
    !touch &&
    !busy &&
    !stopping &&
    !finishing() &&
    !(simulating && frozen);
  const allowStop = !stopping && (active || (busy && !ready));
  for (const id of ["stop", "helpStop"])
    el<HTMLButtonElement>(id).disabled = !allowStop;
  const simulationRunning = device instanceof Simulator && ready && !stopping;
  for (const id of ["turn", "sweep", "hold"])
    el<HTMLButtonElement>(id).disabled =
      !simulationRunning || !!touch || finishing();
  for (const id of ["hot", "lost"])
    el<HTMLButtonElement>(id).disabled = !simulationRunning;
  el<HTMLButtonElement>("freeze").disabled =
    !simulationRunning || !active || !!touch;
  el<HTMLButtonElement>("step").disabled =
    !simulationRunning || !active || !frozen || !!touch;
  el<HTMLButtonElement>("edge").disabled = !canSlow;
  el<HTMLButtonElement>("finish").disabled = !canSlow;
  el("edge").textContent =
    slowdown.mode === "waiting"
      ? "Cancel"
      : slowdown.mode === "idle" || finishing()
        ? "Edging"
        : "Restore";
  el("finish").textContent = finishing() ? "Easing" : "Finish";
  inputs.get("top")!.disabled = !!touch || finishing() || stopping;
  inputs.get("speed")!.disabled = inputs.get("auto")!.disabled = finishing();
  inputs.get("auto")!.checked = settings.auto && !suppressedAuto;
  el("connect").textContent = simulating
    ? "Exit sim"
    : ready
      ? "Disconnect"
      : "Connect";
  el<HTMLButtonElement>("connect").disabled = busy || stopping;
  const selected =
    ready && !active && !current && !busy && !stopping ? preferredSlot() : -1;
  el<HTMLButtonElement>("play").disabled =
    !ready || (!current && selected < 0) || active || busy || stopping;
  el("play").title =
    selected >= 0
      ? "Play slot " + (selected + 1)
      : !current && !slots.some(Boolean)
        ? "Draw a loop first"
        : "Play";
  el<HTMLButtonElement>("shuffle").disabled =
    !ready ||
    (!slots.some(Boolean) && !shuffle) ||
    busy ||
    stopping ||
    finishing() ||
    !!touch;
  el("shuffle").setAttribute("aria-pressed", String(shuffle));
  for (const k of ["script", "jitter"] as const)
    inputs.get(k)!.disabled =
      !ready || !device?.supportsOptions || active || busy || stopping;
  buttons.forEach((b, i) => {
    const destination = i === slots.indexOf(null);
    const saveHere = destination && !!temporary;
    b.disabled =
      !ready ||
      busy ||
      stopping ||
      !!touch ||
      finishing() ||
      (!slots[i] && !saveHere);
    b.querySelector("span")!.textContent = saveHere ? "+" : String(i + 1);

    b.className = slots[i] ? "filled" : "";
    if (destination && touch) b.classList.add("destination", "recording");
    if (saveHere) b.classList.add("destination");
    if (i === selected) b.classList.add("selected");
    if (slots[i] && i === slot && current && !touch)
      b.classList.add(active ? "playing" : "paused");
    b.setAttribute(
      "aria-label",
      "Slot " +
        (i + 1) +
        (saveHere
          ? " save temporary recording"
          : destination && touch
            ? " recording"
            : b.classList.contains("playing")
              ? " playing"
              : b.classList.contains("paused")
                ? " paused"
                : i === selected
                  ? " selected for Play"
                  : slots[i]
                    ? " saved"
                    : " empty"),
    );
  });
  el("version").textContent =
    "Firmware " + (device?.firmware || "—") + " · App " + VERSION;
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
  processed = retime(preview, settings.floor, speed, settings.range);
}
function choose() {
  const available = slots.map((a, i) => (a ? i : -1)).filter((i) => i >= 0);
  const choices =
    available.length > 1 ? available.filter((i) => i !== slot) : available;
  return choices[Math.floor(Math.random() * choices.length)];
}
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
    phase += (elapsed * speed) / 100;
    const duration = processed.at(-1)!.t;
    if (phase >= duration) {
      phase %= duration;
      if (shuffle) {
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
    anchor.offset(span, settings.top, position) + span * y,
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
  limitReached = false;
  current = a;
  rememberSlot(i);
  slot = i;
  shuffle = random;
  if (!resume) phase = 0;
  prepare();
  start();
}
// A press that began before Stop must not become a new start on release.
let playbackEpoch = 0;
for (const button of document.querySelectorAll<HTMLElement>("#shuffle, #play, #slots button")) {
  const presses = new Map<number, number>();
  let keyEpoch: number | undefined;
  button.addEventListener("pointerdown", (e) => {
    presses.set(e.pointerId, playbackEpoch);
  });
  button.addEventListener("pointercancel", (e) => presses.delete(e.pointerId));
  button.addEventListener("keydown", (e) => {
    if (!e.repeat && (e.key === " " || e.key === "Enter")) keyEpoch = playbackEpoch;
  });
  button.addEventListener("click", (e) => {
    const id = (e as PointerEvent).pointerId;
    const began = e.detail ? presses.get(id) : keyEpoch;
    if (e.detail) presses.delete(id);
    else keyEpoch = undefined;
    if (began !== undefined && began !== playbackEpoch) {
      e.preventDefault();
      e.stopImmediatePropagation();
    }
  }, true);
}

function drop() {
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
  pointer = -1;
  session++;
  update();
}
async function stop(disconnect = false, message = "") {
  playbackEpoch++;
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
  el("freeze").textContent = "Freeze";
  slowdown.cancel();
  ramp();
  stopping = true;
  session++;
  if (touch) {
    touch = null;
    pointer = -1;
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
    (el("status").textContent === "Fault" &&
      !simulating &&
      el("notice").textContent?.includes("NOT confirmed"))
  )
    return;
  if (simulating) {
    simulating = false;
    temporary = savedTemporary;
    suppressedAuto = savedSuppression;
    slots = savedSlots;
    Object.assign(settings, savedSettings);
    for (const [k, input] of inputs) {
      if (input.type === "checkbox") input.checked = !!settings[k];
      else {
        input.value = String(settings[k]);
        input.dispatchEvent(new Event("input"));
      }
    }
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
  frozen = false;
  slots = Array(10).fill(null);
  settings.measure = true;
  inputs.get("measure")!.checked = true;
  const sim = (device = new Simulator());
  sim.onLoss = (message) => {
    if (device === sim) void fault(message);
  };
  sim.delay = Number(el<HTMLInputElement>("delay").value);
  el("freeze").textContent = "Freeze";
  resetConnectionSpeed();
  ready = true;
  warn("Simulation only · No Bluetooth");
  status("Ready");
  update();
}
el("simulate").onclick = () => void toggleSimulation();
for (const name of ["sweep", "hold", "turn"] as const)
  el(name).onclick = () => {
    if (device instanceof Simulator && !finishing())
      begin(examples[name], -1, false);
  };
el("delay").oninput = () => {
  if (device instanceof Simulator) {
    device.delay = Number(el<HTMLInputElement>("delay").value);
    el("delayLabel").textContent = device.delay + " ms";
  }
};
el("freeze").onclick = () => {
  frozen = !frozen;
  el("freeze").textContent = frozen ? "Continue" : "Freeze";
  update();
};
el("step").onclick = () => {
  if (device instanceof Simulator && frozen) device.advance(20);
};
el("hot").textContent = motorReading(motorStopC);
el("hot").onclick = () => {
  if (device instanceof Simulator) device.heat();
};
el("lost").onclick = () => {
  if (device instanceof Simulator) device.fail("Bluetooth disconnected");
};
el("connect").onclick = async () => {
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
};
el("options").onclick = () => {
  const panel = el("settings");
  panel.hidden = !panel.hidden;
  el("options").setAttribute("aria-expanded", String(!panel.hidden));
  el("settingsScroll").scrollTop = 0;
};
el("help").onclick = () => help.showModal();
el("close").onclick = () => help.close();
el("stop").onclick = el("helpStop").onclick = () => void stop();
el("play").onclick = () => {
  if (device?.active) return;
  if (current) begin(current, slot, shuffle, true);
  else {
    const i = preferredSlot();
    if (slots[i]) begin(slots[i], i, false);
  }
};
el("shuffle").onclick = () => {
  if (finishing()) return;
  if (device?.active) {
    if (!touch) shuffle = !shuffle;
    update();
    return;
  }
  const i = choose();
  if (slots[i]) begin(slots[i], i, true);
};
function input(e: PointerEvent) {
  const r = graph.getBoundingClientRect(),
    span = settings.range / 100;
  const y = clamp(
    (1 - (e.clientY - r.top) / r.height - (settings.top ? 1 - span : 0)) / span,
  );
  const t = Math.max(0, Math.round(e.timeStamp - downAt));
  if (touch && (!touch.length || t > touch.at(-1)!.t))
    touch.push({ t: touch.length ? t : 0, y });
}
window.addEventListener("resize", () => {
  if (touch) void stop();
});
graph.onpointerdown = (e) => {
  if (finishing()) return;
  if (!ready || busy || stopping || touch || e.button !== 0 || !e.isPrimary) {
    if (!ready) warn("Connect before recording.");
    return;
  }
  if (temporary) {
    recordingHint();
    return;
  }
  limitReached = false;
  slowdown.cancel();
  frozen = false;
  el("freeze").textContent = "Freeze";
  graph.setPointerCapture(e.pointerId);
  pointer = e.pointerId;
  current = null;
  slot = -1;
  shuffle = false;
  touch = [];
  downAt = e.timeStamp;
  input(e);
  start();
};
graph.onpointermove = (e) => {
  if (e.pointerId !== pointer) return;
  for (const point of e.getCoalescedEvents?.() ?? []) input(point);
  input(e);
};
graph.onpointerup = (e) => {
  if (!touch || e.pointerId !== pointer) return;
  input(e);
  finishRecording(now() - downAt >= limitMs);
};
function finishRecording(atLimit: boolean) {
  if (!touch) return;
  pointer = -1;
  limitReached = atLimit;
  try {
    current = record(
      touch,
      atLimit ? limitMs : Math.min(limitMs, now() - downAt),
    );
    touch = null;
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
graph.onlostpointercapture = graph.onpointercancel = (e) => {
  if (e.pointerId === pointer) void stop();
};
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
const sliderColor = getComputedStyle(document.documentElement)
  .getPropertyValue("--slider")
  .trim();
function draw() {
  const w = graph.clientWidth,
    h = graph.clientHeight,
    z = devicePixelRatio;
  if (graph.width !== Math.round(w * z) || graph.height !== Math.round(h * z)) {
    graph.width = Math.round(w * z);
    graph.height = Math.round(h * z);
    ctx.setTransform(z, 0, 0, z, 0, 0);
  }
  ctx.clearRect(0, 0, w, h);
  const reduced = settings.range < 100 && w > 8 && h > 8;
  const inset = reduced ? 4 : 0;
  const {
    y,
    start,
    end: bottom,
    upper,
    lower,
  } = graphScale(h, settings.range, settings.top);
  const center = (upper + lower) / 2;
  if (reduced) {
    ctx.fillStyle = "#102036";
    ctx.fillRect(0, 0, w, h);
    ctx.beginPath();
    ctx.roundRect(inset, upper, w - 2 * inset, lower - upper, 11);
    ctx.fillStyle = "#142742";
    ctx.fill();
    ctx.strokeStyle = "#82c3ff";
    ctx.lineWidth = 1;
    ctx.stroke();
  }
  if (simulating) {
    ctx.fillStyle = "#ffcd78";
    ctx.font = "bold 12px system-ui";
    ctx.textAlign = "left";
    ctx.fillText("SIMULATION", 12, 20);
  }

  ctx.strokeStyle = "#294261";
  ctx.lineWidth = 1;
  ctx.beginPath();
  for (let i = 1; i < 4; i++) {
    const guide = upper + ((lower - upper) * i) / 4;
    ctx.moveTo(inset + 1, guide);
    ctx.lineTo(w - inset - 1, guide);
  }
  ctx.stroke();
  const d = device;
  const end = d?.sent.at(-1),
    marker = settings.leftHand ? 24 : w - 24;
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
  function trace(data: Point[], color: string) {
    ctx.strokeStyle = ctx.fillStyle = color;
    ctx.lineWidth = 2;
    ctx.beginPath();
    for (const p of data) {
      if (to - p.t > 2400) continue;
      const x = graphX(to - p.t, w, settings.leftHand);
      ctx.lineTo(x, y(p.y / 100));
    }
    ctx.stroke();
    for (const p of data) {
      if (to - p.t > 2400) continue;
      const x = graphX(to - p.t, w, settings.leftHand);
      if (x < 0) continue;
      ctx.beginPath();
      ctx.arc(x, y(p.y / 100), 2.7, 0, Math.PI * 2);
      ctx.fill();
    }
  }
  if (d) {
    ctx.save();
    ctx.beginPath();
    ctx.roundRect(
      inset + 1,
      upper + 1,
      w - 2 * inset - 2,
      lower - upper - 2,
      11,
    );
    ctx.clip();
    trace(d.sent, sliderColor);
    if (settings.measure) trace(d.measured, "#ffb16d");
    ctx.restore();
  }
  if (!end) {
    ctx.fillStyle = "#b8cce4";
    ctx.font = "14px system-ui";
    ctx.textAlign = "center";
    ctx.fillText(
      ready ? "Drag here · Lift to loop" : "Connect to record a loop",
      w / 2 - 8,
      h / 2 - 10,
    );
  }
  ctx.save();
  const thumbY = end
    ? Math.min(bottom, Math.max(start, y(end.y / 100)))
    : center;
  ctx.lineWidth = 5;
  ctx.lineCap = "round";
  for (const [from, color] of [
    [start, "#476481"],
    [thumbY, sliderColor],
  ] as const) {
    ctx.strokeStyle = color;
    ctx.beginPath();
    ctx.moveTo(marker, from);
    ctx.lineTo(marker, bottom);
    ctx.stroke();
  }
  ctx.translate(marker, thumbY);
  ctx.rotate(Math.PI / 2);
  ctx.scale(30 / 32, 30 / 32);
  ctx.translate(-16, -16);
  ctx.fillStyle = "#82c3ff";
  ctx.fill(new Path2D("M16 0C29 0 32 3 32 16S29 32 16 32 0 29 0 16 3 0 16 0Z"));
  ctx.lineWidth = 2.5;
  ctx.lineCap = ctx.lineJoin = "round";
  ctx.strokeStyle = "#c6e6ff";
  ctx.stroke(new Path2D("M13 12 8 17 13 22M19 12 24 17 19 22"));
  ctx.strokeStyle = "#173b63";
  ctx.stroke(new Path2D("M13 11 8 16 13 21M19 11 24 16 19 21"));
  ctx.restore();
  if (touch) {
    ctx.textAlign = "center";
    ctx.font = "bold 14px system-ui";
    ctx.fillStyle = "#ffcb75";
    ctx.fillText(el("slotHint").textContent ?? "", w / 2, simulating ? 40 : 21);
  }
}
let lastFrame = 0;
function frame(t: number) {
  if (t - lastFrame > 30) {
    if (device instanceof Simulator && !frozen && device.active)
      device.advance(Math.min(500, t - lastFrame));
    lastFrame = t;
    if (touch) {
      if (now() - downAt >= limitMs) finishRecording(true);
      else recordingHint();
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
        inputs.get("speed")!.value = String(v);
        updateTrack(inputs.get("speed")!);
        el("speedValue").textContent = (v / 100).toFixed(2) + "×";
        timing();
      }
    }
    const charge = device?.charge ?? NaN,
      temp = device?.motorTemperature ?? NaN;
    const color = (s: string) =>
      s === "Critical"
        ? "#ff8989"
        : s === "Warning"
          ? "#ffcd78"
          : s === "Normal"
            ? "#87e4c0"
            : "#b0c1db";
    el("charge").textContent = Number.isFinite(charge) ? charge + "%" : "—";
    el("temperature").textContent = Number.isFinite(temp)
      ? motorReading(temp)
      : "—";
    el("motor").style.color = color(motorLevel(temp));
    el("battery").style.color = color(chargeLevel(charge));
    draw();
  }
  requestAnimationFrame(frame);
}
status("Offline");
update();
requestAnimationFrame(frame);
if (!isSecureContext || !navigator.bluetooth)
  warn("Web Bluetooth unavailable. Open in a supported browser on HTTPS.");

enableInstallation(VERSION, () => !!device || busy || stopping);
