// From android/, install the sibling web project's dependencies and run
// node tests/loop-menu.cjs with Edge installed (or set BROWSER_PATH).
const { createRequire } = require("node:module");
const { chromium } = createRequire(require.resolve("../../web/package.json"))(
  "playwright-core",
);
const { pathToFileURL } = require("node:url");
const assert = require("node:assert/strict");
async function test() {
  const browser = await chromium.launch(
    process.env.BROWSER_PATH
      ? { executablePath: process.env.BROWSER_PATH }
      : { channel: "msedge" },
  );
  try {
    const p = await browser.newPage({
      viewport: { width: 384, height: 750 },
      hasTouch: true,
    });
    p.setDefaultTimeout(2500);
    const errors = [];
    p.on("pageerror", (e) => errors.push(e.message));
    await p.addInitScript(() => {
      window.commands = [];
      window.Preview = { post: (a, b) => commands.push([a, ...JSON.parse(b)]) };
    });
    await p.goto(pathToFileURL("../controller/controller.html").href);
    const render = () => p.evaluate((frame) => window.receive(frame), s);
    const s = {
      session: "2/0",
      phase: "Playing",
      connected: false,
      ready: true,
      active: true,
      sim: true,
      slot: 0,
      prepared: Array(10).fill(false),
      mode: "Idle",
      measure: false,
      targets: [],
      feedback: [],
      library: Array(10).fill(null),
      low: 0,
      high: 100,
      left: false,
      delay: 1,
      goal: 1,
      speed: 100,
      auto: true,
      minimum: 0,
      smooth: 100,
      reduce: 0.7,
      gap: 3,
      shuffle: false,
    };
    for (const i of [0, 1]) {
      s.library[i] = {
        name: "Take " + i,
        duration: 2300,
        wave: [0.5, 0.8, 0.5],
      };
      s.prepared[i] = true;
    }
    await render();
    s.ease = 250;
    await render();
    await p.click("#stop");
    s.pausing = true;
    await render();
    await p.click("#stop");
    assert.deepEqual(await p.evaluate(() => commands.splice(0)), [["pause"], ["stop"]]);
    Object.assign(s, { session: "3/0", ease: 0, pausing: false });
    await render();
    const cdp = await p.context().newCDPSession(p);
    const touch = async (type, x, y) =>
      cdp.send("Input.dispatchTouchEvent", {
        type,
        touchPoints: type === "touchEnd" ? [] : [{ x, y }],
      });
    async function hold(i) {
      const box = await p.locator("#slots button").nth(i).boundingBox();
      await touch("touchStart", box.x + 20, box.y + 20);
      await p.waitForTimeout(200);
      await render();
      await p.waitForTimeout(490);
      assert(await p.isVisible("#loopMenu"), "menu should open during a hold");
      await render();
      assert(await p.isVisible("#loopMenu"), "library refresh dismissed menu");
      await touch("touchEnd");
      await render();
      assert(await p.isVisible("#loopMenu"), "release dismissed menu");
    }
    await hold(0);
    assert(await p.isDisabled("#quickClear"));
    await p.goBack();
    await p.waitForSelector("#loopMenu", { state: "hidden" });
    await hold(1);
    await p.click("#quickClear");
    await render();
    assert.equal(await p.textContent("#clearLabel"), "Confirm clear");
    s.slot = 1;
    await render();
    assert(await p.isDisabled("#quickClear"));
    await p.click("#quickRename");
    assert.equal(await p.inputValue("#loopName"), "Take 1");
    await p.click("#cancelName");
    await p.click("#close");
    await p.waitForTimeout(150);
    await hold(0);
    await p.locator("#graph").tap();
    assert(!(await p.isVisible("#loopMenu")));
    await p.waitForTimeout(150);
    await hold(0);
    await p.click("#stop");
    assert(!(await p.isVisible("#loopMenu")));
    assert.deepEqual(await p.evaluate(() => commands), [["stop"]]);
    await p.waitForTimeout(120);
    Object.assign(s, {
      session: "offline",
      phase: "Offline",
      sim: false,
      connected: false,
      ready: false,
      active: false,
      prepared: Array(10).fill(false),
    });
    await render();
    await p.locator("#slots .editOnly").first().tap();
    await p.click("#quickRename");
    await p.fill("#loopName", "New name");
    await p.click("#saveName");
    await p.click("#close");
    await p.waitForTimeout(120);
    s.library[0].name = "New name";
    await render();
    await hold(1);
    await p.click("#quickClear");
    await p.click("#quickClear");
    assert.deepEqual(await p.evaluate(() => commands), [
      ["stop"],
      ["rename", 0, "New name"],
      ["clear", 1],
    ]);
    assert.deepEqual(errors, []);
  } finally {
    await browser.close();
  }
}
test().catch((error) => {
  console.error(error);
  process.exitCode = 1;
});
