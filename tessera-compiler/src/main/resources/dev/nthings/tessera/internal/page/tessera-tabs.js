const NAVIGATION_KEYS = new Set(["ArrowLeft", "ArrowRight", "Home", "End"]);

class TesseraTabs extends HTMLElement {
  constructor() {
    super();
    this.addEventListener("click", (event) => {
      if (event.defaultPrevented) return;
      const tab = event.target.closest('[role="tab"]');
      if (this.#tabs.includes(tab) && !tab.disabled) this.#select(tab);
    });
    this.addEventListener("keydown", (event) => this.#navigate(event));
    this.addEventListener("focusout", (event) => {
      const tabs = this.#tabs;
      if (!tabs.includes(event.relatedTarget)) this.#tabStop(tabs.find((tab) => tab.ariaSelected === "true"));
    });
  }

  get #tabs() {
    return Array.from(this.querySelector(':scope > [role="tablist"]').children);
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
      tab.ariaSelected = String(tab === selected);
      tab.ariaControlsElements[0].hidden = tab !== selected;
    }
  }
}

customElements.define("tessera-tabs", TesseraTabs);
