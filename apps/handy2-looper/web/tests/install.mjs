import { createServer } from "node:http";
import { readFile } from "node:fs/promises";
import { chromium } from "playwright-core";
import assert from "node:assert/strict";
const scope = "/HardOnToys/handy2-looper/";
let revision = 1;
const server = createServer(async (req, res) => {
  const file = req.url.slice(scope.length) || "index.html";
  if (
    !req.url.startsWith(scope) ||
    !/^(index.html|sw.js|manifest.webmanifest|icon-(192|512).png)$/.test(file)
  ) {
    res.writeHead(404);
    res.end();
    return;
  }
  res.setHeader(
    "content-type",
    file.endsWith(".html")
      ? "text/html"
      : file.endsWith(".js")
        ? "application/javascript"
        : file.endsWith(".png")
          ? "image/png"
          : "application/manifest+json",
  );
  const data = await readFile("dist/" + file);
  res.end(
    file === "sw.js"
      ? data
          .toString()
          .replaceAll("handy2-looper:", "handy2-looper:" + revision)
      : data,
  );
});
await new Promise((r) => server.listen(0, "127.0.0.1", r));
const deadline = setTimeout(() => process.exit(1), 45000);
const browser = await chromium.launch({
  channel: process.env.CHANNEL || "msedge",
});
try {
  const page = await browser.newPage();
  page.setDefaultTimeout(7000);
  const url = "http://127.0.0.1:" + server.address().port + scope;
  await page.goto(url);
  await page.waitForFunction(
    async () => !!(await navigator.serviceWorker.getRegistration())?.active,
  );
  assert.equal(
    await page.evaluate(
      async () => (await navigator.serviceWorker.ready).scope,
    ),
    url,
  );
  await page.click("#options");
  await page.evaluate(() => {
    const e = new Event("beforeinstallprompt", { cancelable: true });
    e.prompt = async () => window.dispatchEvent(new Event("appinstalled"));
    window.dispatchEvent(e);
  });
  await page.click("#install");
  assert.equal(await page.isVisible("#install"), false);
  await page.locator("#range").fill("65");
  await page.evaluate(() => {
    const key = "handy2-looper.web.1";
    const data = JSON.parse(localStorage.getItem(key));
    data.slots[0] = [0.2, 0.3, 0.2];
    localStorage.setItem(key, JSON.stringify(data));
  });
  await page.reload();
  revision++;
  await page.evaluate(async () => {
    window.stillOpen = true;
    await (await navigator.serviceWorker.ready).update();
  });
  await page.waitForFunction(
    async () => !!(await navigator.serviceWorker.getRegistration())?.waiting,
  );
  assert.ok(await page.evaluate(() => window.stillOpen));
  await page.context().setOffline(true);
  await page.reload();
  assert.equal(await page.inputValue("#range"), "65");
  assert.equal(await page.locator("#slots .filled").count(), 1);
  assert.equal(await page.textContent("#status"), "Offline");
  console.log(
    "Offline launch, scoped worker, install event, settings and loop restored without playback",
  );
} finally {
  await browser.close();
  server.close();
  clearTimeout(deadline);
}
