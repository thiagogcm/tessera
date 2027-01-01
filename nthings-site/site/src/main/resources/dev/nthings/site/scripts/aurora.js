const time = new Intl.DateTimeFormat("en-GB", {
  timeZone: "America/Sao_Paulo", hour: "2-digit", minute: "2-digit",
});
const clock = document.querySelector("[data-clock]");
let nextMinute;
function tick() {
  clearTimeout(nextMinute);
  if (!document.hidden) {
    clock.textContent = time.format(Date.now()) + " BRT";
    nextMinute = setTimeout(tick, 60000 - (Date.now() % 60000));
  }
}
tick();
document.addEventListener("visibilitychange", tick);

const sky = document.querySelector(".sky");
const button = document.querySelector(".motion");
const staticView = matchMedia("(prefers-reduced-motion: reduce), (forced-colors: active)");
let paused = false;
let offscreen = false;
try {
  paused = localStorage.getItem("nthings-still") === "true";
} catch {
  // The control still works until navigation.
}

function sync() {
  sky.toggleAttribute("data-still", paused || offscreen || staticView.matches);
  button.hidden = staticView.matches;
  button.toggleAttribute("data-paused", paused);
  button.title = paused ? "Play aurora" : "Pause aurora";
  button.setAttribute("aria-label", button.title);
}
button.addEventListener("click", () => {
  paused = !paused;
  sync();
  try {
    localStorage.setItem("nthings-still", String(paused));
  } catch {
    // Private browsing may have disabled storage.
  }
});
staticView.addEventListener("change", sync);
new IntersectionObserver(([entry]) => {
  offscreen = !entry.isIntersecting;
  sync();
}).observe(sky);
sync();

// Keep the links selected by the published page, including its deployment prefix.
const nav = document.querySelector(".mast nav");
const home = nav.querySelector('a[aria-current="page"]');
const labs = nav.querySelector('a[href$="#labs"]');
function navigation() {
  if (location.hash === labs.hash) {
    home.removeAttribute("aria-current");
    labs.setAttribute("aria-current", "location");
  } else {
    labs.removeAttribute("aria-current");
    home.setAttribute("aria-current", "page");
  }
}
navigation();
addEventListener("hashchange", navigation);
