const KEY = "tessera-color-scheme";
const ORDER = ["system", "light", "dark"];
const root = document.documentElement;

const current = () => {
  const scheme = root.dataset.colorScheme;
  return scheme === "light" || scheme === "dark" ? scheme : "system";
};

const show = (scheme) => {
  if (scheme === "system") delete root.dataset.colorScheme;
  else root.dataset.colorScheme = scheme;
  for (const toggle of document.querySelectorAll("tessera-color-scheme")) toggle.sync();
};

// Changes the scheme with the page as one picture: elements paired between pages stay in it.
const whole = new CSSStyleSheet();
whole.replaceSync(
  ":root{view-transition-name:root!important}:root *{view-transition-name:none!important}",
);

const animate = (scheme) => {
  document.adoptedStyleSheets.push(whole);
  document
    .startViewTransition({ update: () => show(scheme), types: ["color-scheme"] })
    .finished.finally(() => {
      const at = document.adoptedStyleSheets.lastIndexOf(whole);
      if (at >= 0) document.adoptedStyleSheets.splice(at, 1);
    });
};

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
    if ("animated" in this.dataset && moves.matches) animate(next);
    else show(next);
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

customElements.define("tessera-color-scheme", TesseraColorScheme);

// Another tab of the site changed the scheme.
addEventListener("storage", (event) => {
  if (event.key === KEY || event.key === null) {
    show(event.newValue === "light" || event.newValue === "dark" ? event.newValue : "system");
  }
});
