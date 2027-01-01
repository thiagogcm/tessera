package dev.nthings.tessera.internal.authoring;

/// Shared by the render-blocking page module and the browser root's inline Web Image binding. The
/// first installer supplies the document's ordered choices.
public final class SchemePicker {
  private SchemePicker() {}

  public static final String INSTALL =
      """
      (ORDER => {
        const KEY = "tessera-color-scheme";
        if (customElements.get(KEY)) return;
        const root = document.documentElement;
        const choice = value => ORDER.includes(value) ? value : ORDER[0];
        const current = () => choice(root.dataset.colorScheme ?? "system");

        const show = (scheme) => {
          if (scheme === "system") delete root.dataset.colorScheme;
          else root.dataset.colorScheme = scheme;
          for (const toggle of document.querySelectorAll("tessera-color-scheme:defined")) toggle.sync();
        };

        function restore() {
          try {
            show(choice(localStorage.getItem(KEY)));
          } catch {
            // Keep a page-local choice when storage is disabled.
          }
        }
        restore();
        addEventListener("pageshow", event => { if (event.persisted) restore(); });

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
              if (next === "system" && ORDER[0] === "system") localStorage.removeItem(KEY);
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
            // Parser-created hosts can connect before their button or select exists.
            if (this.firstElementChild) this.sync();
            else document.addEventListener("DOMContentLoaded", () => this.sync(), { once: true });
          }

          sync() {
            const select = this.querySelector("select");
            if (select) select.value = current();
            else {
              const button = this.querySelector("button");
              if (button) button.ariaLabel = this.getAttribute("data-label-" + current());
            }
          }
        }

        customElements.define(KEY, TesseraColorScheme);

        // Another tab of the site changed the scheme.
        addEventListener("storage", (event) => {
          if (event.key === KEY || event.key === null) restore();
        });
      })
      """;
}
