import test from "node:test";
import assert from "node:assert/strict";
import { build } from "esbuild";
import { readFile } from "node:fs/promises";
const ref = JSON.parse(await readFile("tests/android.json"));
const api = await build({
  stdin: {
    contents:
      'export * from "./src/ease"; export * from "./src/slowdown"; export * from "./src/auto"; export * from "./src/simulator"; export * from "./src/motion"; export * from "./src/health"; export * from "./src/ble"; export * from "./src/rpc";',
    resolveDir: process.cwd(),
  },
  bundle: true,
  format: "esm",
  write: false,
});
const {
  LoopEase,
  StrokeAnchor,
  motorReading,
  at,
  graphX,
  graphScale,
  Slowdown,
  AutoRamp,
  connectionSpeed,
  TouchClock,
  smooth,
  curve,
  retime,
  record,
  targets,
  valid,
  Handy,
  Simulator,
  examples,
  checkTemperature,
  fields,
  request,
} = await import(
  "data:text/javascript;base64," +
    Buffer.from(api.outputFiles[0].contents).toString("base64")
);
test("synthetic hold and sweep match Android Kotlin output", () => {
  const s = smooth(ref.raw);
  s.forEach((v, i) => assert.ok(Math.abs(v - ref.smooth[i]) < 1e-12));
  const p = curve(ref.raw, s, 100, 70);
  assert.deepEqual(
    p.map((v) => v.t),
    ref.reduced,
  );
  assert.deepEqual(
    retime(p, 20, 25, 50).map((v) => v.t),
    ref.times,
  );
  assert.deepEqual(
    curve(ref.raw, s, 0, 0).map((v) => v.y),
    ref.raw,
  );
});
test("sampling closes a seam without leaving the normalized stroke", () => {
  const loop = record(
    [
      { t: 0, y: 0.15 },
      { t: 80, y: 0.85 },
    ],
    80,
  );
  assert.ok(valid(loop));
  assert.equal(loop.at(-1), loop[0]);
  assert.throws(() => record([], 60001));
  const take = record(
    [
      { t: 0, y: 0.1 },
      { t: 59999, y: 0.7 },
    ],
    60000,
  );
  assert.ok(valid(take));
  assert.ok(take.length >= 3001 && take.length <= 3101);
  assert.equal(valid([0, Infinity]), false);
});
test("preserves holds and reversals, combines straight runs", () => {
  const p = [0, 0, 0, 0.1, 0.2, 0.3, 0.2, 0.1].map((y, i) => ({
    t: i * 20,
    y,
  }));
  assert.deepEqual(
    targets(p, 80).map((p) => p.t),
    [0, 40, 100, 140],
  );
});
test("temperature interlocks and protocol errors", () => {
  for (const t of [NaN, Infinity, 60, 70])
    assert.throws(() => checkTemperature(t));
  checkTemperature(59.99);
  assert.throws(() => fields(Uint8Array.of(10, 4, 0)));
  assert.equal(
    fields(request(7, 715, []))
      .body(2)
      .num(2),
    7,
  );
});
test("HSP options follow setup and require confirmation before motion", async () => {
  for (const scenario of [
    "off",
    "on",
    "jitter",
    "rejected",
    "stopped",
    "unsupported",
  ]) {
    const d = new Handy(),
      calls = [];
    d.firmware = scenario === "unsupported" ? "4.3.0" : "4.4.0";
    d.call = async (m, b) => {
      calls.push(m);
      if (m === 874 || m === 873) {
        assert.deepEqual([...b], [8, 1]);
        if (scenario === "stopped") await d.stop();
        return {
          has: () => true,
          body: () => ({
            num: (k) =>
              Number(scenario !== "rejected" && k === (m === 874 ? 16 : 14)),
          }),
        };
      }
      if (m === 842) throw Error("sensor checkpoint");
    };
    const run = d.run(
      () => 0,
      () => 80,
      () => false,
      {
        script: !["off", "jitter"].includes(scenario),
        jitter: scenario !== "off",
      },
    );
    if (scenario === "stopped") await run;
    else
      await assert.rejects(
        run,
        scenario === "rejected" ? /not confirmed/ : /sensor checkpoint/,
      );
    assert.deepEqual(calls, [
      715,
      701,
      841,
      860,
      ...{
        on: [874, 873, 842],
        off: [842],
        jitter: [873, 842],
        rejected: [874],
        stopped: [874, 715],
        unsupported: [842],
      }[scenario],
    ]);
  }
});
test("Stop cancels preparation before a delayed response", async () => {
  const d = new Handy(),
    calls = [];
  d.call = async (m) => {
    calls.push(m);
  };
  const running = d.run(
    () => 0,
    () => 80,
    () => false,
  );
  await d.stop();
  await running;
  assert.deepEqual(calls, [715, 715]);
  assert.equal(d.active, false);
});
test("failed or hot sensors prevent HSP playback", async () => {
  for (const t of [NaN, 60, 72]) {
    const d = new Handy(),
      calls = [];
    d.call = async (m) => {
      calls.push(m);
      return { has: () => Number.isFinite(t), num: () => t };
    };
    await assert.rejects(
      d.run(
        () => 0,
        () => 80,
        () => true,
      ),
      /temperature|Motor/,
    );
    assert.ok(!calls.includes(863));
  }
});
test("stroke anchor eases both directions and reverses from the current offset", () => {
  for (const span of [0.5, 0.7, 1])
    for (const top of [true, false]) {
      const a = new StrokeAnchor();
      let last = a.offset(span, top, 0.5);
      assert.equal(last, top ? 1 - span : 0);
      for (let i = 0; i < 100; i++) {
        const next = a.offset(span, !top, 0.5);
        assert.ok(Math.abs(next - last) <= 0.007501);
        last = next;
      }
      assert.equal(last, top ? 0 : 1 - span);
      for (let i = 0; i < 40; i++) last = a.offset(span, top, 0.5);
      assert.ok(Math.abs(a.offset(span, !top, 0.5) - last) <= 0.007501);
    }
  assert.ok(new StrokeAnchor().offset(0.5, true, 0) < 0.001);
  assert.ok(new StrokeAnchor().offset(0.5, false, 1) > 0.499);
});
test("display temperature follows regional preferences", () => {
  assert.equal(motorReading(60, "en-US"), "140.0°F");
  assert.equal(motorReading(60, "nl-NL"), "60,0°C");
  assert.equal(motorReading(60, "en-GB"), "60.0°C");
  assert.equal(motorReading(60, "en-US-u-mu-celsius"), "60.0°C");
  assert.equal(motorReading(60, "en-GB-u-mu-fahrenhe"), "140.0°F");
  assert.equal(motorReading(60, "en-GB-u-rg-uszzzz"), "140.0°F");
});
test("one self-contained release file", async () => {
  const a = await readFile("dist/index.html", "utf8");
  const { version } = JSON.parse(await readFile("package.json"));
  assert.equal(
    a,
    await readFile("dist/handy2-looper-" + version + ".html", "utf8"),
  );
  const logo =
    "data:image/png;base64," +
    (await readFile("icons/icon-192.png")).toString("base64");
  assert.equal(a.split(logo).length, 3);
  assert.doesNotMatch(
    a
      .replace(/url\("data:image\/svg\+xml,[^"]*"\)/g, "")
      .replaceAll('href="' + logo + '"', "")
      .replaceAll('src="' + logo + '"', "")
      .replace(
        /url\(["']?data:image\/svg\+xml;base64,[A-Za-z0-9+/=]+["']?\)/g,
        "",
      ),
    /<script[^>]+src=|<link[^>]+href=|<img[^>]+src=|@import\s|url\(/i,
  );
});
test("simulation advances in reproducible frames, delays feedback and clears queued work on fault", async () => {
  const sim = new Simulator();
  let calls = 0,
    error = "";
  sim.onLoss = (m) => (error = m);
  sim.delay = 40;
  await sim.run(
    (t) => {
      calls++;
      return t / 1000;
    },
    () => 40,
    () => true,
  );
  sim.advance(100);
  assert.equal(calls, 5);
  assert.equal(sim.measured.at(-1).y, 6);
  assert.equal(sim.sent.at(-1).y, 10);
  sim.heat();
  assert.match(error, /Motor/);
  sim.advance(100);
  assert.equal(calls, 5);
  for (const a of Object.values(examples)) {
    assert.ok(valid(a));
    assert.equal(a[0], a.at(-1));
  }
});

test("live diagonal interpolates through BLE refills, holds and reversals", () => {
  const history = [
    { t: 0, y: 0.2 },
    { t: 150, y: 0.35 },
    { t: 300, y: 0.5 },
    { t: 400, y: 0.5 },
    { t: 500, y: 0.4 },
  ];
  const clock = new TouchClock();
  const actual = [];
  for (const end of [100, 200, 300, 400, 500]) {
    const inputs = history.filter((p) => p.t <= end + 100);
    for (let t = end - 80; t <= end; t += 20) {
      actual.push(at(inputs, clock.time(t, end + 100)));
    }
  }
  for (const [i, y] of actual.entries()) {
    const t = (i + 1) * 20;
    const goal =
      t <= 300 ? 0.2 + t / 1000 : t <= 400 ? 0.5 : 0.5 - (t - 400) / 1000;
    assert.ok(Math.abs(y - goal) < 1e-8);
  }
  assert.equal(clock.time(610, 620), 521);
  assert.equal(clock.time(490, 620), 540);
  assert.equal(clock.time(620, 551), 551);
  assert.equal(at(history, 900), 0.4);
});

test("Bluetooth queue sends a continuous diagonal across three live batches", async (t) => {
  let wall = 1300,
    batches = 0;
  t.mock.method(performance, "now", () => wall);
  const d = new Handy();
  const drag = [
    { t: 1000, y: 0.2 },
    { t: 1500, y: 0.7 },
  ];
  d.call = async (method) => {
    if (method === 842)
      return { has: () => true, num: (k) => (k === 3 ? 25 : 0.2) };
    if (method === 863) wall += 100;
    if (method === 861) {
      batches++;
      if (batches === 4) d.active = false;
      if (batches > 1) wall += 100;
      return fields();
    }
  };
  await d.run(
    (_, source) => at(drag, source),
    () => 80,
    () => false,
  );
  assert.equal(batches, 4);
  assert.equal(d.sent.at(-1).t, 500);
  for (const p of d.sent) assert.equal(p.y, 20 + p.t / 10);
});

test("graph scale leaves room for both ends of the vertical slider", () => {
  for (const height of [112, 320, 700])
    for (const percent of [50, 75, 99, 100])
      for (const top of [true, false]) {
        const { y, start, end, upper, lower } = graphScale(
          height,
          percent,
          top,
        );
        assert.ok(upper >= 0 && lower <= height);
        assert.ok(start - upper >= 16 && lower - end >= 16);
        assert.equal(y(top ? 1 : percent / 100), start);
        assert.equal(y(top ? 1 - percent / 100 : 0), end);
        assert.ok(start < end);
      }
});
test("graph mirrors asymmetric sample ages beside the thumb", () => {
  for (const width of [300, 740])
    for (const age of [0, 160, 920, 2400]) {
      const left = graphX(age, width, true);
      assert.ok(Math.abs(left + graphX(age, width, false) - width) < 1e-8);
      assert.ok(Math.abs((left - 45) / (width - 63) - age / 2400) < 1e-8);
    }
});
test("Android slowdown timings, bounds, taper and cancellation", () => {
  const a = new Slowdown();
  a.arm(0, 25, 5, 15, 75);
  assert.equal(a.speed(20000), 25);
  a.arm(0, 100, 5, 5, 50);
  assert.equal(a.speed(4999), 100);
  assert.equal(a.speed(6000), 75);
  assert.equal(a.speed(7000), 50);
  a.finish(1000, 100, 0.3);
  for (let t = 1000; t <= 5000; t += 20) {
    const y = t % 800 < 400 ? 0 : 1;
    if (t >= 3000)
      assert.ok(
        Math.abs(a.position(t, y) - 0.3) <= Math.abs(y - 0.3) / 2 + 1e-8,
      );
    assert.equal(a.complete(t), t === 5000);
  }
  assert.equal(a.speed(5000), 25);
  assert.equal(a.position(5000, 1), 0.3);
  a.cancel();
  assert.equal(a.complete(10000), false);
});
test("Auto ignores idle time and caps each connection without raising slow speeds", () => {
  for (const manual of [25, 100, 175]) {
    const initial = Math.min(100, manual);
    assert.equal(connectionSpeed(manual, false), manual);
    const ramp = new AutoRamp();
    for (let i = 0; i < 2; i++) {
      const t = i * 5000000;
      const speed = connectionSpeed(manual, true);
      assert.equal(speed, initial);
      assert.equal(ramp.advance(t + 900000, speed, false), initial);
      assert.equal(ramp.advance(t + 900001, speed, true), initial);
      const raised = ramp.advance(t + 1000000, speed, true);
      assert.ok(raised > initial);
      assert.equal(ramp.advance(t + 1000001, raised, false), raised);
      assert.equal(ramp.advance(t + 3000000, raised, true), raised);
      ramp.reset();
    }
  }
});

test("early pause ramps from the current rate and zero bypasses easing", () => {
  const ease = new LoopEase();
  ease.begin(100, 500);
  assert.equal(ease.rate(100), 0);
  assert.equal(ease.rate(350), 0.5);
  ease.pause(350, 500);
  assert.equal(ease.rate(350), 0.5);
  assert.equal(ease.rate(600), 0.25);
  assert.equal(ease.complete(849), false);
  assert.equal(ease.complete(850), true);
  assert.equal(ease.rate(900), 0);
  ease.begin(900, 0);
  assert.equal(ease.rate(900), 1);
  assert.equal(ease.pausing, false);
});
