import { chromium } from "playwright-core";
import { pathToFileURL } from "node:url";
import assert from "node:assert/strict";
const browser = await chromium.launch({
  channel: process.env.CHANNEL || "msedge",
});
try {
  const page = await browser.newPage({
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
  const box = () => page.locator("#graph").boundingBox(),
    initial = await box();
  await page.click("#options");
  await page.tap("#leftHand");
  await page.reload();
  const bounds = (id) => page.locator(id).boundingBox();
  assert.ok((await bounds("#stop")).x < (await bounds("#play")).x);
  await page.setViewportSize({ width: 640, height: 320 });
  await page.click("#options");
  assert.ok((await box()).x < (await bounds("#panel")).x);
  assert.ok((await box()).height > 75);
  await page.uncheck("#leftHand");
  assert.ok((await box()).x > (await bounds("#panel")).x);
  assert.ok((await bounds("#stop")).x + (await bounds("#stop")).width <= 640);
  await page.setViewportSize({ width: 390, height: 844 });
  await page.click("summary");
  assert.deepEqual(await box(), initial);
  await page.click("#options");
  await page.click("#options");
  await page.click("#simulate");
  await page.click("#sweep");
  await page.click("#freeze");
  await page.click("#step");
  assert.equal(await page.textContent("#status"), "Playing");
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
  assert.ok(!(await page.evaluate(() => window.calls)).includes(863));
  const x = initial.x + 100,
    y = initial.y + 80;
  await page.mouse.move(x, y);
  await page.mouse.down();
  await state("Recording");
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
  if (process.env.PREVIEW) await page.screenshot({ path: process.env.PREVIEW });
  await page.click("#help");
  await page.click("#helpStop");
  await state("Paused");
  await page.click("#close");
  assert.equal(await page.evaluate(() => window.calls.at(-1)), 715);
  await page.click("#play");
  await state("Playing");
  await page.evaluate(() => (window.temperature = 60));
  await state("Fault");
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
  assert.deepEqual(errors, []);
  console.log(
    "Browser passed: settings, recording, HSP, help Stop, resume, thermal fault, local storage",
  );
} finally {
  await browser.close();
}
