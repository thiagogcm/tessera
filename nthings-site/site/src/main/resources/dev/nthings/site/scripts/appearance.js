// This module blocks first paint. It may run before the parser reaches the button.
const root = document.documentElement;
const key = "tessera-color-scheme";
const motion = matchMedia("(prefers-reduced-motion: no-preference)");

function restore() {
  let light = false;
  try {
    light = localStorage.getItem(key) === "light";
  } catch {
    // Also allow changing this page's appearance when storage is disabled.
  }
  root.dataset.colorScheme = light ? "light" : "dark";
}
restore();

function connect() {
  const toggle = document.querySelector(".appearance");
  function sync() {
    toggle.title = root.dataset.colorScheme === "light" ? "Switch to dark mode" : "Switch to light mode";
    toggle.setAttribute("aria-label", toggle.title);
  }
  function change() {
    root.dataset.colorScheme = root.dataset.colorScheme === "light" ? "dark" : "light";
    sync();
    try {
      localStorage.setItem(key, root.dataset.colorScheme);
    } catch {
      // The choice stays until navigation.
    }
  }
  sync();
  toggle.hidden = false;
  toggle.addEventListener("click", () => {
    if (motion.matches && document.startViewTransition) document.startViewTransition(change);
    else change();
  });
  addEventListener("pageshow", event => {
    if (event.persisted) { restore(); sync(); }
  });
  addEventListener("storage", event => {
    if (event.key === key) { restore(); sync(); }
  });
}
if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", connect);
else connect();
