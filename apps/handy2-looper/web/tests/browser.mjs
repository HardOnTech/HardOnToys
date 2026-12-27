import { chromium } from "playwright-core";
import { pathToFileURL } from "node:url";
import assert from "node:assert/strict";
const browser = await chromium.launch({
  channel: process.env.CHANNEL || "msedge",
});
try {
  const page = await browser.newPage({
    locale: "en-US",
    viewport: { width: 390, height: 844 },
    hasTouch: true,
  });
  const errors = [];
  page.on("pageerror", (e) => errors.push(e.message));
  page.setDefaultTimeout(5000);
  await page.addInitScript(() => {
    window.calls = [];
    window.requests = 0;
    window.temperature = 24;
    const varint = (n) =>
      n < 128 ? [n] : [(n & 127) | 128, ...varint(n >>> 7)];
    const msg = (k, b) => [...varint(k * 8 + 2), ...varint(b.length), ...b];
    const f = (k, n) => [
      8 * k + 5,
      ...new Uint8Array(new Float32Array([n]).buffer),
    ];
    const rx = new EventTarget();
    window.subscriptions = 0;
    rx.startNotifications = async () => {
      window.subscriptions++;
    };
    rx.stopNotifications = async () => {};
    const tx = {
      writeValueWithResponse: async (data) => {
        let i = 2;
        const read = () => {
          let x = 0,
            m = 1;
          while (i < data.length) {
            const b = data[i++];
            x += (b & 127) * m;
            if (b < 128) return x;
            m *= 128;
          }
          throw Error("truncated");
        };
        read();
        read();
        read();
        const id = read(),
          method = read() >> 3;
        window.calls.push(method);
        if (method === 713 && window.failure === "write")
          return new Promise(() => {});
        if (method === 713 && window.failure === "silent") return;
        const info = {
          713: [24, 1],
          718: msg(3, [52, 46, 52, 46, 48]),
          842: [...f(1, 0.5), ...f(3, window.temperature)],
          873: msg(1, []),
          874: msg(1, []),
        };
        const bytes = Uint8Array.from(
          msg(4, [8, ...varint(id), ...msg(method, info[method] || [])]),
        );
        if (
          method === 713 &&
          window.failure === "first" &&
          window.calls.length === 1
        ) {
          window.stale = bytes;
          return;
        }
        if (method === 713 && window.stale) {
          rx.value = new DataView(window.stale.buffer);
          rx.dispatchEvent(new Event("characteristicvaluechanged"));
          window.stale = null;
        }
        if (window.failure === "stale") bytes[3] = 99;
        rx.value = new DataView(bytes.buffer);
        rx.dispatchEvent(new Event("characteristicvaluechanged"));
      },
    };
    const gatt = {
      connected: true,
      disconnect() {
        this.connected = false;
      },
      connect: async () => gatt,
      getPrimaryService: async () => ({
        getCharacteristic: async (id) => (id.startsWith("77835032") ? tx : rx),
      }),
    };
    const device = Object.assign(new EventTarget(), { gatt });
    Object.defineProperty(navigator, "bluetooth", {
      value: {
        requestDevice: async () => {
          window.requests++;
          return device;
        },
      },
    });
  });
  await page.goto(pathToFileURL("dist/index.html").href);
  await page.click("#takeTour");
  await page.click("#tourNext");
  assert.equal(await page.textContent("#tourTitle"), "Draw a loop");
  await page.click("#tourBack");
  for (let i = 1; i <= 9; i++) {
    assert.equal(await page.textContent("#tourStep"), i + " / 9");
    await page.click("#tourNext");
  }
  assert.equal(await page.isVisible("#tour"), false);
  assert.deepEqual(
    await page.evaluate(() => [window.requests, window.calls.length]),
    [0, 0],
  );
  await page.reload();
  await page.waitForFunction(
    () => document.querySelector("#state").textContent === "Offline",
  );
  assert.equal(await page.isVisible("#tourOffer"), false);
  await page.click("#help");
  await page.click("#replayTour");
  await page.click("#close");
  await page.waitForTimeout(150);
  for (const width of [320, 360, 390, 412, 1024]) {
    await page.setViewportSize({ width, height: 844 });
    assert.ok(
      await page.evaluate(() => {
        const icon = document.querySelector(".brand img");
        const rect = icon.getBoundingClientRect();
        return (
          icon.naturalWidth === 192 &&
          rect.width >= 28 &&
          rect.width === rect.height &&
          document.querySelector("#help").getBoundingClientRect().right <=
            innerWidth
        );
      }),
    );
  }
  await page.setViewportSize({ width: 390, height: 844 });
  const box = () => page.locator("#graph").boundingBox(),
    initial = await box();
  const click = (id) => page.click("#" + id);
  const connect = async () => {
    await click("device");
    await click("link");
  };
  const sim = async () => {
    await click("device");
    await click("trySim");
  };
  const state = async (text) =>
    page.waitForFunction(
      (t) => document.querySelector("#state").textContent === t,
      text,
    );
  const unavailable = async (...ids) => {
    for (const id of ids)
      assert.ok(await page.isDisabled("#" + id), id + " must be unavailable");
  };
  const checkDock = async () => {
    const r = await page.locator("#stop").boundingBox();
    assert(
      r &&
        r.height >= 40 &&
        r.y >= 0 &&
        r.y + r.height <= page.viewportSize().height,
    );
  };
  await click("options");
  await page.check("#left");
  await page.reload();
  await page.waitForSelector("main.left");
  await click("options");
  await checkDock();
  await page.setViewportSize({ width: 640, height: 320 });
  await checkDock();
  await page.uncheck("#left");
  await click("close");
  await page.setViewportSize({ width: 390, height: 844 });
  await page.locator("#lower").press("End");
  assert.equal(await page.getAttribute("#lower", "aria-valuenow"), "50");
  assert.match(await page.textContent("#rate"), /2.00×/);
  await page.locator("#lower").press("Home");
  await page.locator("#upper").press("Home");
  assert.equal(await page.getAttribute("#upper", "aria-valuenow"), "50");
  await click("options");
  await page.locator("summary").filter({ hasText: "Playback" }).click();
  await page.uncheck("#compensate");
  assert.equal(await page.textContent("#rate"), "1.00×");
  await click("close");
  await page.locator("#upper").press("End");
  await sim();
  await state("SIM · Ready");
  await click("options");
  await page.locator("#lab summary").click();
  await click("sweep");
  await state("SIM · Playing");
  await click("freeze");
  await click("step");
  await click("freeze");
  await click("close");
  await click("edge");
  await click("edge");
  await click("finish");
  await unavailable("finish", "shuffle", "edge");
  await state("SIM · Paused");
  await click("play");
  await state("SIM · Playing");
  await click("options");
  await page.locator("summary").filter({ hasText: "Advanced" }).click();
  const ease = page.locator("#ease");
  assert.equal(await ease.inputValue(), "250");
  await ease.press("End");
  assert.equal(await ease.inputValue(), "500");
  await click("close");
  await click("stop");
  await state("SIM · Pausing");
  await state("SIM · Paused");
  await click("play");
  await state("SIM · Playing");
  await click("stop");
  await state("SIM · Pausing");
  await click("stop");
  await state("SIM · Paused");
  await click("play");
  await state("SIM · Playing");
  await click("options");
  await click("hot");
  await state("SIM · Fault");
  await click("device");
  await state("Offline");
  assert.equal(await page.locator("#graph .legend, #band").count(), 0);
  assert.equal(await page.textContent("#hint"), "");
  assert.doesNotMatch(
    await page.textContent("#subtitle"),
    /Hold to edit|Connect to play/i,
  );
  assert.ok(await page.locator("#upper").getAttribute("aria-valuetext"));
  assert.deepEqual(
    await page.evaluate(() => [window.requests, window.calls.length]),
    [0, 0],
  );
  assert.equal(await page.locator("#slots .filled").count(), 0);
  await connect();
  await state("Ready");
  assert.ok(
    !(await page.evaluate(() => window.calls)).some((m) =>
      [873, 874, 863].includes(m),
    ),
  );
  const x = initial.x + 100,
    y = initial.y + 80;
  await page.mouse.move(x, y);
  await page.mouse.down();
  await state("Recording");
  assert.equal(await page.isDisabled("#device"), true);
  await unavailable("edge", "finish", "shuffle", "play");
  await page.setViewportSize({ width: 844, height: 390 });
  await page.waitForFunction(
    () => document.querySelector("#state").textContent !== "Recording",
  );
  await page.mouse.up();
  await page.setViewportSize({ width: 390, height: 844 });
  assert.equal(await page.locator("#slots .filled").count(), 0);
  await page.mouse.move(x, y);
  await page.mouse.down();
  await page.mouse.move(x, y + 100, { steps: 10 });
  await page.mouse.up();
  await state("Playing");
  await page.waitForFunction(() => window.calls.includes(863));
  assert.ok(await page.locator("#slots .selected > svg").isVisible());
  // Release a press that began before Stop, including a real touch sequence.
  const cdp = await page.context().newCDPSession(page);
  for (const selector of ["#shuffle", "#slots button:first-child"]) {
    const b = await page.locator(selector).boundingBox();
    await cdp.send("Input.dispatchTouchEvent", {
      type: "touchStart",
      touchPoints: [{ x: b.x + 10, y: b.y + 10 }],
    });
    await page.evaluate(() => document.querySelector("#stop").click());
    await state("Paused");
    const starts = () =>
      page.evaluate(() => window.calls.filter((n) => n === 863).length);
    const before = await starts();
    await cdp.send("Input.dispatchTouchEvent", {
      type: "touchEnd",
      touchPoints: [],
    });
    await page.waitForTimeout(500);
    assert.equal(await page.textContent("#state"), "Paused");
    assert.equal(await starts(), before);
    await page.click("#play");
    await state("Playing");
    await page.waitForFunction(
      (n) => window.calls.filter((v) => v === 863).length > n,
      before,
    );
  }
  await cdp.detach();
  await page.click("#edge");
  assert.equal((await page.textContent("#edge")).trim(), "Restore");
  await page.click("#edge");
  await page.click("#finish");
  await state("Finishing");
  assert.equal(await page.isDisabled("#shuffle"), true);
  if (process.env.PREVIEW) await page.screenshot({ path: process.env.PREVIEW });
  await page.click("#help");
  await page.click("#stop");
  await state("Paused");
  await page.click("#close");
  assert.equal(await page.evaluate(() => window.calls.at(-1)), 715);
  await page.click("#play");
  await state("Playing");
  await page.click("#edge");
  await page.evaluate(() => (window.temperature = 60));
  await state("Fault");
  await unavailable("edge", "finish", "shuffle", "play", "stop");
  assert.equal(await page.evaluate(() => window.calls.at(-1)), 715);
  await page.reload();
  await state("Offline");
  assert.equal(await page.locator("#slots .filled").count(), 1);
  await page.locator("#slots .filled").first().click();
  await click("quickRename");
  await page.fill("#loopName", "Offline wave");
  await click("saveName");
  await click("close");
  await page.reload();
  await state("Offline");
  assert.match(await page.textContent("#slots"), /Offline wave/);
  await page.locator("#slots .filled").first().click({ delay: 750 });
  await click("quickClear");
  assert.equal(await page.textContent("#clearLabel"), "Confirm clear");
  await page.keyboard.press("Escape");
  assert.deepEqual(
    await page.evaluate(() => [window.calls.length, window.requests]),
    [0, 0],
  );
  for (const failure of ["write", "silent", "stale", "cancel", "first"]) {
    await page.reload();
    await page.evaluate(
      (f) => (window.failure = f === "cancel" ? "silent" : f),
      failure,
    );
    await connect();
    if (failure === "cancel") {
      await page.click("#stop");
      await page.waitForTimeout(4300);
      assert.equal(
        await page.evaluate(() => window.calls.filter((n) => n === 713).length),
        1,
      );
      assert.equal(await page.evaluate(() => window.subscriptions), 1);
      continue;
    }
    await page.waitForFunction(
      () =>
        ["Offline", "Ready"].includes(
          document.querySelector("#state").textContent,
        ),
      null,
      { timeout: 11000 },
    );
    const calls = await page.evaluate(() => window.calls);
    assert.equal(
      calls.filter((n) => n === 713).length,
      failure === "write" ? 1 : 2,
    );
    assert.equal(
      await page.evaluate(() => window.subscriptions),
      failure === "write" ? 1 : 2,
    );
    assert.ok(!calls.includes(863));
    if (failure === "first") await state("Ready");
    else {
      assert.ok(calls.every((n) => n === 713));
      assert.match(
        await page.textContent("#notice"),
        failure === "write"
          ? /write timed out/
          : failure === "stale"
            ? /no matching capability reply/
            : /no Bluetooth notifications/,
      );
    }
  }
  await page.reload();
  await state("Offline");
  await connect();
  await state("Ready");
  assert.equal(await page.locator("#slots .selected").count(), 1);
  await page.waitForFunction(
    () =>
      document.querySelector("#state").textContent === "Ready" &&
      document.body.innerText.includes("75.2°F"),
  );
  if (process.env.READY_PREVIEW)
    await page.screenshot({ path: process.env.READY_PREVIEW });
  assert.ok(!(await page.evaluate(() => window.calls)).includes(863));
  await page.click("#play");
  await state("Playing");
  await page.waitForFunction(() => window.calls.includes(863));
  assert.ok(await page.locator("#slots .selected > svg").isVisible());
  await page.click("#stop");
  await state("Pausing");
  await state("Paused");
  // Jump only the recording clock, leaving the virtual device and event loop running.
  await page.reload();
  await sim();
  await page.evaluate(() => {
    const real = performance.now.bind(performance);
    window.offset = 0;
    performance.now = () => real() + window.offset;
  });
  const drag = async () => {
    await page.mouse.move(x, y);
    await page.mouse.down();
    await state("SIM · Recording");
    assert.equal(await page.isDisabled("#device"), true);
    await page.mouse.move(x, y + 100, { steps: 5 });
  };
  await drag();
  assert.equal(await page.locator("#slots .rec").textContent(), "01");
  await page.evaluate(() => (window.offset = 50500));
  await page.waitForFunction(() =>
    document.querySelector("#hint").textContent.includes("Stops in"),
  );
  if (process.env.RECORDING_PREVIEW)
    await page.screenshot({ path: process.env.RECORDING_PREVIEW });
  await page.evaluate(() => (window.offset = 61000));
  await state("SIM · Paused");
  await page.mouse.up();
  assert.equal(await page.locator("#slots .filled").count(), 1);
  assert.equal(await page.locator("#slots .rec").count(), 0);
  assert.equal(await page.textContent("#state"), "SIM · Paused");
  await page.evaluate(() => (window.offset = 0));
  for (let i = 1; i <= 10; i++) {
    await drag();
    await page.mouse.up();
    await state("SIM · Playing");
  }
  await page.click("#stop");
  await state("SIM · Paused");
  assert.match(await page.textContent("#hint"), /Temporary/);
  const target = page.locator("#slots button").nth(4);
  await target.click({ delay: 750 });
  await click("quickClear");
  await click("quickClear");
  assert.equal(
    await target.getAttribute("aria-label"),
    "Save temporary recording",
  );
  await target.click();
  assert.equal(await page.locator("#slots .filled").count(), 10);
  assert.equal(await page.textContent("#state"), "SIM · Paused");
  assert.deepEqual(errors, []);
  console.log(
    "Browser passed: settings, recording, HSP, help Stop, resume, thermal fault, local storage",
  );
} finally {
  await browser.close();
}
