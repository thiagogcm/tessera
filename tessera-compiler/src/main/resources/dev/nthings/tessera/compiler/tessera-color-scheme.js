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

class TesseraColorScheme extends HTMLElement {
  constructor() {
    super();
    this.addEventListener("click", () => {
      const next = ORDER[(ORDER.indexOf(current()) + 1) % ORDER.length];
      try {
        if (next === "system") localStorage.removeItem(KEY);
        else localStorage.setItem(KEY, next);
      } catch {
        // Storage can be unavailable; the choice then lasts for this page only.
      }
      show(next);
    });
  }

  connectedCallback() {
    this.sync();
  }

  sync() {
    this.querySelector("button").ariaLabel = `Color scheme: ${current()}`;
  }
}

customElements.define("tessera-color-scheme", TesseraColorScheme);

// Another tab of the site changed the scheme.
addEventListener("storage", (event) => {
  if (event.key === KEY || event.key === null) {
    show(event.newValue === "light" || event.newValue === "dark" ? event.newValue : "system");
  }
});
