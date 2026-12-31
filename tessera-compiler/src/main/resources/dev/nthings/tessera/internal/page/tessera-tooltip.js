// Shows an element's tooltip while the element is hovered or focused, or the tooltip is hovered.
// Leaving waits a moment, so the pointer can move onto the tooltip; Escape dismisses it until the
// element is left. The tooltip is the popover that `data-tessera-tooltip` names.
const LEAVE_DELAY = 120;

class Tooltip {
  #trigger;
  #popup;
  #focused = false;
  #overPopup = false;
  #overTrigger = false;
  #dismissed = false;
  #timer = 0;

  constructor(trigger, popup) {
    this.#trigger = trigger;
    this.#popup = popup;
    trigger.addEventListener("pointerenter", (event) => {
      if (event.pointerType !== "touch") this.#update(() => (this.#overTrigger = true));
    });
    trigger.addEventListener("pointerleave", () => this.#update(() => (this.#overTrigger = false)));
    trigger.addEventListener("focusin", () => this.#update(() => (this.#focused = true)));
    trigger.addEventListener("focusout", (event) =>
      this.#update(() => (this.#focused = trigger.contains(event.relatedTarget)))
    );
    popup.addEventListener("pointerenter", () => this.#update(() => (this.#overPopup = true)));
    popup.addEventListener("pointerleave", () => this.#update(() => (this.#overPopup = false)));
    // A page can hold many tooltips, so each listens for Escape only while it is shown.
    const dismiss = (event) => this.#dismiss(event);
    popup.addEventListener("beforetoggle", (event) => {
      if (event.newState === "open") document.addEventListener("keydown", dismiss);
      else document.removeEventListener("keydown", dismiss);
    });
    if (trigger.contains(document.activeElement)) this.#update(() => (this.#focused = true));
  }

  #update(change) {
    change();
    clearTimeout(this.#timer);
    if (this.#overTrigger || this.#overPopup || this.#focused) {
      // Only HTML elements can be popover invokers. SVG triggers use named CSS anchors.
      if (!this.#dismissed) {
        const source = this.#trigger;
        this.#popup.showPopover(source instanceof HTMLElement ? { source } : {});
      }
    } else {
      this.#dismissed = false;
      this.#timer = setTimeout(() => this.#popup.hidePopover(), LEAVE_DELAY);
    }
  }

  // Escape hides the tooltip even when another handler used the same key press.
  #dismiss(event) {
    if (
      event.key !== "Escape" || event.isComposing || event.altKey || event.ctrlKey || event.metaKey
    ) return;
    event.preventDefault();
    this.#overPopup = false;
    this.#dismissed = this.#overTrigger || this.#focused;
    clearTimeout(this.#timer);
    this.#popup.hidePopover();
  }
}

for (const trigger of document.querySelectorAll("[data-tessera-tooltip]")) {
  new Tooltip(trigger, document.getElementById(trigger.dataset.tesseraTooltip));
}
