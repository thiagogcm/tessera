const NAVIGATION_KEYS = new Set(["ArrowLeft", "ArrowRight", "Home", "End"]);

const panelOf = (tab) => tab.ariaControlsElements[0];

class TesseraTabs extends HTMLElement {
  constructor() {
    super();
    this.addEventListener("click", (event) => {
      if (event.defaultPrevented) return;
      const tab = event.target.closest('[role="tab"]');
      if (this.#tabs.includes(tab) && !tab.disabled) this.#select(tab);
    });
    this.addEventListener("keydown", (event) => this.#navigate(event));
    // The browser is about to show a closed panel: find in page or a link reached its content.
    this.addEventListener("beforematch", (event) => {
      const tab = this.#tabs.find((tab) => panelOf(tab) === event.target);
      if (tab) this.#select(tab);
    });
    this.addEventListener("focusout", (event) => {
      if (!this.#tabs.includes(event.relatedTarget)) this.#tabStop(this.#selected);
    });
  }

  connectedCallback() {
    // A link may have reached a closed panel, and the browser shown it, before this module ran.
    const reached = this.#tabs.find((tab) => tab.ariaSelected !== "true" && !panelOf(tab).hidden);
    const selected = reached ?? this.#selected;
    if (selected) this.#select(selected);
  }

  get #tabs() {
    return Array.from(this.querySelector(':scope > [role="tablist"]').children);
  }

  get #selected() {
    return this.#tabs.find((tab) => tab.ariaSelected === "true");
  }

  #navigate(event) {
    if (
      event.defaultPrevented || event.isComposing || event.altKey || event.ctrlKey || event.metaKey
    ) return;
    if (!NAVIGATION_KEYS.has(event.key)) return;
    const enabled = this.#tabs.filter((tab) => !tab.disabled);
    const current = enabled.indexOf(event.target.closest('[role="tab"]'));
    if (current < 0) return;

    // Home/End jump to the ends; arrows wrap and follow visual (RTL-aware) order.
    const rtl = getComputedStyle(this).direction === "rtl";
    const forward = rtl ? "ArrowLeft" : "ArrowRight";
    const backward = rtl ? "ArrowRight" : "ArrowLeft";
    const next = {
      [forward]: (current + 1) % enabled.length,
      [backward]: (current - 1 + enabled.length) % enabled.length,
      Home: 0,
      End: enabled.length - 1,
    }[event.key];

    event.preventDefault();
    const target = enabled[next];
    if (this.dataset.activation === "manual") this.#tabStop(target);
    else this.#select(target);
    target.focus();
  }

  #tabStop(stop) {
    for (const tab of this.#tabs) tab.tabIndex = tab === stop ? 0 : -1;
  }

  #select(selected) {
    this.#tabStop(selected);
    for (const tab of this.#tabs) {
      const active = tab === selected;
      const panel = panelOf(tab);
      tab.ariaSelected = String(active);
      panel.hidden = active ? false : tab.disabled ? true : "until-found";
      panel.tabIndex = active ? 0 : -1;
      // A findable panel keeps its box, which assistive technology would announce as empty.
      panel.ariaHidden = active ? null : "true";
    }
  }
}

customElements.define("tessera-tabs", TesseraTabs);
