interface InstallPrompt extends Event {
  prompt(): Promise<unknown>;
}
export function enableInstallation() {
  const action = document.getElementById("install") as HTMLButtonElement;
  const status = document.getElementById("installStatus")!;
  const standalone = matchMedia("(display-mode: standalone)");
  const hosted =
    isSecureContext &&
    /^https?:$/.test(location.protocol) &&
    "serviceWorker" in navigator;
  if (!hosted) {
    status.textContent =
      "Installation requires the hosted HTTPS app in a supported browser.";
    return;
  }
  // Keep the downloadable document independent and never register a worker outside the app directory.
  if (
    !location.pathname.endsWith("/") &&
    !location.pathname.endsWith("/index.html")
  )
    return;
  let prompt: InstallPrompt | undefined,
    installed = standalone.matches;
  function refresh() {
    action.hidden = installed || !prompt;
    status.textContent = installed
      ? "Installed on this device."
      : prompt
        ? "Install to open from the home screen."
        : "In Edge on Android, look for Install app or Add to phone in the browser menu. If unavailable, keep using this tab.";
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
    if (!prompt || installed) return;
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
        if (reg.waiting)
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
