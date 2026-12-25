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
const css = await read("src/style.css");
const html = (await read("src/index.html"))
  .replace("/* STYLE */", () => css)
  .replace("/* BUNDLE */", () => outputFiles[0].text);
if (/<(?:script|img|link)\b[^>]+(?:src|href)=/i.test(html))
  throw Error("External asset");
await mkdir("dist", { recursive: true });
await writeFile("dist/index.html", html);
await writeFile("dist/handy2-looper-" + version + ".html", html);
