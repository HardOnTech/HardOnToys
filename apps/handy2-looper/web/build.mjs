import { build } from "esbuild";
import { readFile, mkdir, writeFile } from "node:fs/promises";
const read = (p) => readFile(p, "utf8");
const { version } = JSON.parse(await read("package.json"));
const { outputFiles } = await build({
  entryPoints: ["src/app.ts"],
  bundle: true,
  format: "iife",
  target: "es2022",
  write: false,
  minify: true,
  define: { VERSION: JSON.stringify(version) },
});

const icon =
  "data:image/png;base64," +
  (await readFile("icons/icon-192.png")).toString("base64");
const html = (await read("../controller/controller.html"))
  .replace("APP_VERSION", version)
  .replaceAll("Looper Preview", "Handy2 Looper")
  .replace("<!-- PLATFORM_SETTINGS -->", await read("src/settings.html"))
  .replace(
    "<!-- BACKGROUND -->",
    "Hiding the page requests Stop. Stop and disconnect before switching apps. Use Web Bluetooth on HTTPS. In Chrome on Android, use the browser menu to install.",
  )
  .replace(
    "default-src 'none';",
    "default-src 'none'; worker-src 'self'; manifest-src 'self'; connect-src 'self';",
  )
  .replace(
    "</head>",
    '<meta name="theme-color" content="#0d1521"><link rel="icon" type="image/png" href="LOOPER_ICON"></head>',
  )
  .replace(
    /<header>\s*<b[\s\S]*?Looper<\/b\s*>/,
    '<header><b class="brand"><img alt="" src="LOOPER_ICON" width="28" height="28">Handy2 Looper</b>',
  )
  .replace(
    "</body>",
    () => "<script>" + outputFiles[0].text + "</script></body>",
  );
if (/<(?:script|img|link)\b[^>]+(?:src|href)=(?!"LOOPER_ICON")/i.test(html))
  throw Error("External asset");
await mkdir("dist", { recursive: true });
const standalone = html.replaceAll("LOOPER_ICON", icon);
await writeFile("dist/index.html", standalone);
await writeFile("dist/handy2-looper-" + version + ".html", standalone);

import { createHash } from "node:crypto";
const icons = await Promise.all(
  [192, 512].map((size) => readFile("icons/icon-" + size + ".png")),
);
const manifest = await read("manifest.webmanifest");
const worker = await read("worker/service.ts");
const fingerprint = createHash("sha256")
  .update(standalone)
  .update(manifest)
  .update(icons[0])
  .update(icons[1])
  .update(worker)
  .digest("hex");
await writeFile("dist/manifest.webmanifest", manifest);
for (const [i, size] of [192, 512].entries())
  await writeFile("dist/icon-" + size + ".png", icons[i]);
await build({
  entryPoints: ["worker/service.ts"],
  bundle: true,
  minify: true,
  define: {
    BUILD: JSON.stringify(fingerprint),
    VERSION: JSON.stringify(version),
  },
  outfile: "dist/sw.js",
});
