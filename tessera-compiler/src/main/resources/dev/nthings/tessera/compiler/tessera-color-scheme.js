const KEY = "tessera-color-scheme";
const ORDER = ["system", "light", "dark"];
const root = document.documentElement;

const choice = (value) => (value === "light" || value === "dark" ? value : "system");
const current = () => choice(root.dataset.colorScheme);

const show = (scheme) => {
  if (scheme === "system") delete root.dataset.colorScheme;
  else root.dataset.colorScheme = scheme;
  for (const toggle of document.querySelectorAll("tessera-color-scheme:defined")) toggle.sync();
};

// The page holds its first paint for this script, so a saved choice never flashes the system scheme.
try {
  show(choice(localStorage.getItem(KEY)));
} catch {
  // Storage can be unavailable; the page then follows the system.
}

// A change of scheme moves the page as one picture: elements paired between pages stay in it.
const whole = new CSSStyleSheet();
whole.replaceSync(
  ":root:active-view-transition-type(color-scheme){view-transition-name:root!important}" +
    ":root:active-view-transition-type(color-scheme) *{view-transition-name:none!important}",
);
document.adoptedStyleSheets.push(whole);

const moves = matchMedia("(prefers-reduced-motion: no-preference)");

class TesseraColorScheme extends HTMLElement {
  constructor() {
    super();
    this.addEventListener("click", (event) => {
      if (event.target.closest("button")) {
        this.#choose(ORDER[(ORDER.indexOf(current()) + 1) % ORDER.length]);
      }
    });
    this.addEventListener("change", (event) => {
      if (event.target.matches("select")) this.#choose(event.target.value);
    });
  }

  #choose(next) {
    try {
      if (next === "system") localStorage.removeItem(KEY);
      else localStorage.setItem(KEY, next);
    } catch {
      // Storage can be unavailable; the choice then lasts for this page only.
    }
    const update = () => show(next);
    if ("animated" in this.dataset && moves.matches) {
      document.startViewTransition({ update, types: ["color-scheme"] });
    } else update();
  }

  connectedCallback() {
    this.sync();
  }

  sync() {
    const select = this.querySelector("select");
    if (select) select.value = current();
    else this.querySelector("button").ariaLabel = `Color scheme: ${current()}`;
  }
}

// The script runs before the body is parsed, and an element needs its control to connect.
const define = () => customElements.define("tessera-color-scheme", TesseraColorScheme);
if (document.readyState === "loading") {
  document.addEventListener("DOMContentLoaded", define, { once: true });
} else define();

// Another tab of the site changed the scheme.
addEventListener("storage", (event) => {
  if (event.key === KEY || event.key === null) show(choice(event.newValue));
});
