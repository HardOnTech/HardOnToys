// Use a native vertical range so the handle remains visible on touch browsers.
export function addScrollHandle(view: HTMLElement) {
  const rail = document.createElement("div");
  rail.className = "scrollRail";
  if (view.id) rail.id = view.id + "Rail";
  view.before(rail);
  const handle = document.createElement("input");
  handle.type = "range";
  handle.className = "scrollHandle";
  handle.setAttribute(
    "aria-label",
    view.id === "notice"
      ? "Scroll warning"
      : view.id
        ? "Scroll settings"
        : "Scroll help",
  );
  handle.setAttribute("aria-orientation", "vertical");
  handle.hidden = true;
  rail.append(view, handle);
  const sync = () => {
    handle.value = String(view.scrollTop);
  };
  const resize = () => {
    handle.hidden = true;
    if (view.clientHeight && view.scrollHeight > view.clientHeight) {
      handle.hidden = false;
      const h = view.clientHeight;
      handle.style.setProperty(
        "--length",
        Math.min(h * 0.68, Math.max(46, (h * h) / view.scrollHeight)) + "px",
      );
      handle.max = String(view.scrollHeight - view.clientHeight);
      sync();
    }
  };
  handle.oninput = () => {
    view.scrollTop = handle.valueAsNumber;
  };
  view.addEventListener("scroll", sync);
  new ResizeObserver(resize).observe(rail);
  new MutationObserver(resize).observe(view, {
    childList: true,
    subtree: true,
    attributes: true,
    attributeFilter: ["hidden", "open"],
  });
  resize();
}
