declare const BUILD: string;
declare const VERSION: string;
const worker = self as unknown as ServiceWorkerGlobalScope;
const scope = worker.registration.scope;
const prefix = "handy2-looper:" + scope + ":";
const cacheName = prefix + BUILD;
const shell = [
  "index.html",
  "manifest.webmanifest",
  "icon-192.png",
  "icon-512.png",
].map((file) => new URL(file, scope).href);
worker.addEventListener("install", (event) => {
  event.waitUntil(
    caches
      .open(cacheName)
      .then((cache) =>
        cache.addAll(shell.map((url) => new Request(url, { cache: "reload" }))),
      ),
  );
});
// Wait until all open sessions finish before activating new code.
worker.addEventListener("activate", (event) => {
  event.waitUntil(
    caches
      .keys()
      .then((keys) =>
        Promise.all(
          keys
            .filter((k) => k.startsWith(prefix) && k !== cacheName)
            .map((k) => caches.delete(k)),
        ),
      ),
  );
});
worker.addEventListener("fetch", (event) => {
  if (event.request.method !== "GET") return;
  const url = new URL(event.request.url);
  url.search = "";
  url.hash = "";
  const key =
    url.href === scope ||
    url.href === new URL("handy2-looper-" + VERSION + ".html", scope).href
      ? shell[0]
      : url.href;
  if (!shell.includes(key)) return;
  event.respondWith(
    caches
      .open(cacheName)
      .then(async (cache) => (await cache.match(key)) ?? fetch(event.request)),
  );
});
