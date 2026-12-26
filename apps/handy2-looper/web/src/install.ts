interface InstallPrompt extends Event {
  prompt(): Promise<unknown>;
}
export function enableInstallation(version: string, connected: () => boolean) {
  const guide = document.getElementById("installGuide")!;
  const instructions = /EdgA\//.test(navigator.userAgent)
    ? "Edge: open the browser menu and look for Add to phone or Install app. Choose Install if offered."
    : /Android/.test(navigator.userAgent)
      ? "Chrome: open ⋮ → Install and create shortcut (or Add to Home screen) → Install."
      : "Open your browser menu and look for Install app, or use the install icon in the address bar.";
  const action = document.getElementById("install") as HTMLButtonElement;
  const status = document.getElementById("installStatus")!;
  const standalone = matchMedia("(display-mode: standalone)");
  const hosted =
    isSecureContext &&
    /^https?:$/.test(location.protocol) &&
    "serviceWorker" in navigator;
  if (!hosted) {
    status.textContent =
      "To install, open the hosted HTTPS app in Chrome or Edge. Downloaded files cannot be installed.";
    return;
  }
  // Keep the downloadable document independent and never register a worker outside the app directory.
  if (
    !location.pathname.endsWith("/") &&
    !location.pathname.endsWith("/index.html") &&
    !location.pathname.endsWith("/handy2-looper-" + version + ".html")
  )
    return;
  let prompt: InstallPrompt | undefined,
    installed = standalone.matches;
  function refresh() {
    action.hidden = installed;
    guide.hidden = true;
    action.setAttribute("aria-expanded", "false");
    status.textContent = installed
      ? "Installed on this device."
      : prompt
        ? "Install to open from the home screen."
        : "";
  }
  window.addEventListener("beforeinstallprompt", (event) => {
    event.preventDefault();
    prompt = event as InstallPrompt;
    refresh();
  });
  window.addEventListener("appinstalled", () => {
    installed = true;
    prompt = undefined;
    refresh();
  });
  standalone.addEventListener("change", () => {
    if (standalone.matches) installed = true;
    refresh();
  });
  action.onclick = async () => {
    if (installed) return;
    if (connected() || !prompt) {
      const text = connected()
        ? "Stop and disconnect before installing."
        : instructions + " A shortcut can still open in a tab.";
      guide.hidden = !guide.hidden && guide.textContent === text;
      guide.textContent = text;
      action.setAttribute("aria-expanded", String(!guide.hidden));
      return;
    }
    const request = prompt;
    prompt = undefined;
    refresh();
    try {
      await request.prompt();
    } catch {
      refresh();
    }
  };
  refresh();
  const link = document.createElement("link");
  link.rel = "manifest";
  link.href = "./manifest.webmanifest";
  document.head.append(link);
  navigator.serviceWorker
    .register("./sw.js", { scope: "./", updateViaCache: "none" })
    .then((reg) => {
      const explain = () => {
        if (reg.active && reg.waiting)
          status.textContent =
            "Update ready. Stop and disconnect, then close all app windows and reopen.";
      };
      explain();
      reg.addEventListener("updatefound", () =>
        reg.installing?.addEventListener("statechange", explain),
      );
    })
    .catch(() => {
      status.textContent = "Offline setup failed. Reopen online to retry.";
    });
}
