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
  await page.click("#options");
  await page.tap("#leftHand");
  await page.reload();
  const bounds = (id) => page.locator(id).boundingBox();
  const checkScrollSide = async (side) => {
    const direction = (selector) =>
      page
        .locator(selector)
        .evaluate((node) => getComputedStyle(node).direction);
    for (const selector of ["#settingsScroll", "article", "#notice"])
      assert.equal(await direction(selector), side);
    for (const selector of ["#speed", "#settings", "article p:first-of-type"])
      assert.equal(await direction(selector), "ltr");
  };
  await checkScrollSide("rtl");
  const checkDock = async () => {
    const graph = await box();
    const tiles = await page
      .locator("#slots button")
      .evaluateAll((buttons) =>
        buttons.map((b) => b.getBoundingClientRect().toJSON()),
      );
    assert.equal(tiles.length, 10);
    const expected = Math.min(
      88,
      Math.max(48, page.viewportSize().height * 0.07),
    );
    assert.ok(tiles.every((b) => Math.abs(b.height - expected) < 1));
    const wide = page.viewportSize().width > page.viewportSize().height;
    const pane = wide ? await bounds("#panel") : graph;
    assert.ok(Math.abs(tiles[0].x - pane.x) < 1);
    assert.ok(Math.abs(tiles[9].right - pane.x - pane.width) < 1);
    const stop = await bounds("#stop");
    assert.ok(tiles[9].bottom <= stop.y);
    if (wide) {
      const speed = await bounds("#speedPanel"),
        hint = await bounds("#slotHint");
      assert.ok(
        Math.abs(speed.x - graph.x) < 1 && hint.y + hint.height <= graph.y,
      );
      assert.ok(Math.abs(stop.y + stop.height - graph.y - graph.height) < 1);
      assert.ok(Math.abs(pane.width - graph.width) < 1);
      assert.ok(graph.height > 110);
    } else assert.ok(Math.abs(stop.y + stop.height - graph.y) < 1);
    assert.ok(stop.height >= (page.viewportSize().height <= 540 ? 53 : 67));
  };
  await checkDock();
  assert.ok((await bounds("#stop")).x < (await bounds("#play")).x);
  await page.setViewportSize({ width: 640, height: 320 });
  await page.click("#options");
  assert.ok((await box()).x < (await bounds("#panel")).x);
  await checkDock();
  assert.ok((await box()).height > 75);
  await page.uncheck("#leftHand");
  await checkScrollSide("ltr");
  await checkDock();
  assert.ok((await box()).x > (await bounds("#panel")).x);
  assert.ok((await bounds("#stop")).x + (await bounds("#stop")).width <= 640);
  await page.setViewportSize({ width: 390, height: 844 });
  await page.click("summary");
  assert.deepEqual(await box(), initial);
  const dockBounds = () =>
    Promise.all(["#speedPanel", "#slotHint", "#slots"].map(bounds));
  const fullGraph = await box();
  const rangeFrame = async (percent, top) => {
    await page.locator("#range").fill(String(percent));
    await page.locator("#top").setChecked(top);
    await page.waitForFunction(
      ({ percent, top }) => {
        const c = document.querySelector("#graph"),
          ctx = c.getContext("2d");
        const blue = (y) =>
          ctx.getImageData(
            Math.floor(c.width / 3),
            Math.floor(y * c.height),
            1,
            1,
          ).data[2];
        if (percent === 100) return blue(0.1) === 0 && blue(0.9) === 0;
        const middle = top
          ? 0.25 + 10.5 / c.clientHeight
          : 0.75 - 10.5 / c.clientHeight;
        return (
          blue(middle) > 66 &&
          blue(0.1) === (top ? 66 : 54) &&
          blue(0.9) === (top ? 54 : 66)
        );
      },
      { percent, top },
      { timeout: 3000 },
    );
    assert.deepEqual(await box(), fullGraph);
  };
  await rangeFrame(50, true);
  await rangeFrame(50, false);
  await rangeFrame(100, true);
  // The idle handle is centered, with turquoise below and the inactive track above.
  const track = await page.locator("#graph").evaluate((canvas) => {
    const ctx = canvas.getContext("2d");
    const at = (fraction) => Array.from(
      ctx.getImageData(canvas.width - 24, Math.floor(canvas.height * fraction), 1, 1).data,
    );
    return [at(0.25), at(0.75)];
  });
  assert.deepEqual(track, [[71, 100, 129, 255], [128, 229, 199, 255]]);
  const anchored = await dockBounds();
  const scrollHandle = page.locator("#settingsScrollRail .scrollHandle");
  assert.ok(await scrollHandle.isVisible());
  await scrollHandle.press("End");
  assert.ok(
    await page.locator("#settingsScroll").evaluate((v) => v.scrollTop > 0),
  );
  await scrollHandle.press("Home");
  assert.equal(anchored[0].y + anchored[0].height + 3, anchored[1].y);
  await page
    .locator("#settingsScroll")
    .evaluate((p) => (p.scrollTop = p.scrollHeight));
  assert.deepEqual(await dockBounds(), anchored);
  await checkDock();
  await page.click("#options");
  await page.click("#options");
  await page.click("#simulate");
  const unavailable = async (...ids) => {
    for (const id of ids) assert.ok(await page.isDisabled("#" + id), id);
  };
  await unavailable(
    "edge",
    "finish",
    "play",
    "stop",
    "shuffle",
    "freeze",
    "step",
  );
  await page.click("#sweep");
  await checkDock();
  await page.click("#freeze");
  await unavailable("edge", "finish", "play");
  await page.click("#step");
  await page.click("#freeze");
  assert.equal(await page.textContent("#status"), "Playing");
  await page.click("#edge");
  assert.equal(await page.textContent("#edge"), "Cancel");
  await page.click("#edge");
  assert.equal(await page.textContent("#edge"), "Edging");
  await page.click("#edge");
  await page.click("#finish");
  assert.equal(await page.textContent("#finish"), "Easing");
  assert.equal(await page.isDisabled("#speed"), true);
  assert.equal(await page.isDisabled("#top"), true);
  await unavailable("edge", "finish", "shuffle", "turn");
  await page.waitForFunction(
    () => document.querySelector("#status").textContent === "Paused",
    null,
    { timeout: 8500 },
  );
  await unavailable("edge", "finish", "stop", "step", "freeze");
  assert.equal(await page.inputValue("#speed"), "25");
  assert.equal(await page.isDisabled("#speed"), false);
  await page.click("#play");
  await page.click("#edge");
  await page.click("#hot");
  await page.waitForFunction(
    () => document.querySelector("#status").textContent === "Fault",
  );
  await page.click("#connect");
  await page.click("#simulate");
  await page.click("#lost");
  await page.waitForFunction(
    () => document.querySelector("#status").textContent === "Fault",
  );
  await page.click("#connect");
  await page.click("#options");
  assert.deepEqual(
    await page.evaluate(() => [window.requests, window.calls.length]),
    [0, 0],
  );
  assert.equal(await page.locator("#slots .filled").count(), 0);
  await page.click("#connect");
  const state = (text) =>
    page.waitForFunction(
      (text) => document.querySelector("#status").textContent === text,
      text,
    );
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
  assert.equal(await page.isDisabled("#top"), true);
  await unavailable("edge", "finish", "shuffle", "play", "simulate");
  await page.setViewportSize({ width: 844, height: 390 });
  await page.waitForFunction(
    () => document.querySelector("#status").textContent !== "Recording",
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
  assert.ok(await page.locator("#slots .playing .triangle").isVisible());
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
    const starts = () => page.evaluate(() => window.calls.filter(n => n === 863).length);
    const before = await starts();
    await cdp.send("Input.dispatchTouchEvent", { type: "touchEnd", touchPoints: [] });
    await page.waitForTimeout(500);
    assert.equal(await page.textContent("#status"), "Paused");
    assert.equal(await starts(), before);
    await page.click("#play");
    await state("Playing");
    await page.waitForFunction(n => window.calls.filter(v => v === 863).length > n, before);
  }
  await cdp.detach();
  await page.click("#edge");
  assert.equal(await page.textContent("#edge"), "Cancel");
  await page.click("#edge");
  await page.click("#finish");
  assert.equal(await page.textContent("#finish"), "Easing");
  assert.equal(await page.isDisabled("#shuffle"), true);
  if (process.env.PREVIEW) await page.screenshot({ path: process.env.PREVIEW });
  await page.click("#help");
  await page.click("#helpStop");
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
  for (const failure of ["write", "silent", "stale", "cancel", "first"]) {
    await page.reload();
    await page.evaluate(
      (f) => (window.failure = f === "cancel" ? "silent" : f),
      failure,
    );
    await page.click("#connect");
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
          document.querySelector("#status").textContent,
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
  await page.click("#connect");
  await state("Ready");
  assert.equal(await page.locator("#slots .selected").count(), 1);
  await page.waitForFunction(
    () =>
      document.querySelector("#status").textContent === "Ready" &&
      document.body.innerText.includes("75.2°F"),
  );
  if (process.env.READY_PREVIEW)
    await page.screenshot({ path: process.env.READY_PREVIEW });
  assert.ok(!(await page.evaluate(() => window.calls)).includes(863));
  await page.click("#play");
  await state("Playing");
  await page.waitForFunction(() => window.calls.includes(863));
  assert.ok(await page.locator("#slots .playing .triangle").isVisible());
  await page.click("#stop");
  await state("Paused");
  // Jump only the recording clock, leaving the virtual device and event loop running.
  await page.reload();
  await page.click("#options");
  await page.click("#simulate");
  await page.click("#options");
  await page.evaluate(() => {
    const real = performance.now.bind(performance);
    window.offset = 0;
    performance.now = () => real() + window.offset;
  });
  const drag = async () => {
    await page.mouse.move(x, y);
    await page.mouse.down();
    await state("Recording");
    assert.equal(await page.isDisabled("#top"), true);
    await page.mouse.move(x, y + 100, { steps: 5 });
  };
  await drag();
  assert.equal(await page.locator("#slots .recording").textContent(), "1");
  assert.ok(await page.locator("#slots .record-dot").first().isVisible());
  await page.evaluate(() => (window.offset = 50500));
  await page.waitForFunction(() =>
    document.querySelector("#slotHint").textContent.includes("Stops in"),
  );
  if (process.env.RECORDING_PREVIEW)
    await page.screenshot({ path: process.env.RECORDING_PREVIEW });
  await page.evaluate(() => (window.offset = 61000));
  await state("Paused");
  await page.mouse.up();
  assert.equal(await page.locator("#slots .filled").count(), 1);
  assert.equal(await page.locator("#slots .recording").count(), 0);
  assert.equal(await page.textContent("#status"), "Paused");
  await page.evaluate(() => (window.offset = 0));
  for (let i = 1; i <= 10; i++) {
    await drag();
    await page.mouse.up();
    await state("Playing");
  }
  await page.click("#stop");
  await state("Paused");
  assert.match(await page.textContent("#slotHint"), /Temporary/);
  const target = page.locator("#slots button").nth(4);
  await target.hover();
  await page.mouse.down();
  await page.waitForSelector("#slots [data-clearing] .trash", {
    state: "visible",
  });
  await page.mouse.up();
  assert.equal(await page.textContent("#status"), "Paused");
  assert.ok(await target.locator(".disk").isVisible());
  await target.click({ delay: 1750 });
  assert.equal(await target.textContent(), "+");
  await target.click();
  assert.equal(await page.locator("#slots .filled").count(), 10);
  assert.equal(await page.textContent("#status"), "Paused");
  assert.deepEqual(errors, []);
  console.log(
    "Browser passed: settings, recording, HSP, help Stop, resume, thermal fault, local storage",
  );
} finally {
  await browser.close();
}
