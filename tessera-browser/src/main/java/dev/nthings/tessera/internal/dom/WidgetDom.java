package dev.nthings.tessera.internal.dom;

import org.graalvm.webimage.api.JS;
import org.graalvm.webimage.api.JSObject;
import org.jspecify.annotations.Nullable;

/// Native operations used by the built-in widget controllers.
public final class WidgetDom {
  private WidgetDom() {}

  @JS.Coerce
  @JS(
      args = {"node", "hidden"},
      value = "node.hidden = hidden;")
  public static native void hidden(JSObject node, boolean hidden);

  @JS.Coerce
  @JS(
      args = {"node", "other"},
      value = "return node.contains(other);")
  public static native boolean contains(JSObject node, @Nullable JSObject other);

  @JS.Coerce
  @JS(
      args = {"event", "selector"},
      value = "return event.target.closest?.(selector) || null;")
  public static native @Nullable JSObject closest(JSObject event, String selector);

  @JS("return document;")
  public static native JSObject document();

  /// The tooltip of `node` beneath `host`, which its `data-tessera-tooltip` attribute names.
  /// Content the page adds outside the root with the same id is not its tooltip.
  @JS(
      args = {"host", "node"},
      value = "return host.querySelector('#' + CSS.escape(node.dataset.tesseraTooltip));")
  public static native JSObject tooltip(JSObject host, JSObject node);

  @JS.Coerce
  @JS(
      args = {"node"},
      value = "return getComputedStyle(node).direction === 'rtl';")
  public static native boolean rtl(JSObject node);

  /// The button that opens the popover `node` is in, such as the menu of a menu item, or `null`.
  @JS.Coerce
  @JS(
      args = {"node"},
      value =
          """
          const panel = node.closest('[popover]');
          if (!panel) return null;
          return Array.from(document.querySelectorAll('button[commandfor]'))
              .find(button => button.commandForElement === panel) ?? null;
          """)
  public static native @Nullable JSObject menuButton(JSObject node);

  @JS(
      args = {"node"},
      value = "node.click();")
  public static native void click(JSObject node);

  /// Whether a widget must leave a key or click `event` alone: it is handled already or
  /// [#reserved].
  public static boolean skip(JSObject event) {
    return Dom.flag(event, "defaultPrevented") || reserved(event);
  }

  /// Whether `event` belongs to an input method composition, or has a modifier that gives it
  /// another meaning.
  @JS.Coerce
  @JS(
      args = {"event"},
      value =
          """
          return event.isComposing === true || event.altKey || event.ctrlKey || event.metaKey;
          """)
  public static native boolean reserved(JSObject event);

  /// The text a `CopyButton` copies.
  @JS.Coerce
  @JS(
      args = {"button"},
      value = "return button.dataset.tesseraCopy;")
  public static native String copyValue(JSObject button);

  /// What a `CopyButton` shows.
  public enum CopyState {
    IDLE,
    BUSY,
    COPIED,
    FAILED
  }

  /// Shows `state` in the attributes of `button` and in the live region beside it.
  public static void copyState(JSObject button, CopyState state) {
    copyState(button, state.name());
  }

  @JS.Coerce
  @JS(
      args = {"button", "state"},
      value =
          """
          const mark = (name, set) =>
            set ? button.setAttribute(name, 'true') : button.removeAttribute(name);
          mark('aria-busy', state === 'BUSY');
          mark('data-copied', state === 'COPIED');
          mark('data-copy-failed', state === 'FAILED');
          const status = button.parentElement?.querySelector('[data-tessera-copy-status]');
          const {copiedLabel, failedLabel} = button.dataset;
          if (status) status.textContent = {COPIED: copiedLabel, FAILED: failedLabel}[state] ?? '';
          """)
  private static native void copyState(JSObject button, String state);

  /// Defines the element of color scheme pickers as `tessera-color-scheme.js` does, unless the page
  /// or an earlier root did, and restores the saved choice. `host` tells which choices there are.
  @JS.Coerce
  @JS(
      args = {"host"},
      value =
          """
          const KEY = 'tessera-color-scheme';
          if (customElements.get(KEY)) return;
          const root = document.documentElement;
          const picker = host.querySelector('select');
          const ORDER = picker
            ? Array.from(picker.options, option => option.value)
            : Object.keys(host.dataset).filter(name => name.startsWith('label'))
                .map(name => name.slice('label'.length).toLowerCase());
          const choice = value => ORDER.includes(value) ? value : ORDER[0];
          const current = () => choice(root.dataset.colorScheme ?? 'system');
          const show = scheme => {
            if (scheme === 'system') delete root.dataset.colorScheme;
            else root.dataset.colorScheme = scheme;
            for (const element of document.querySelectorAll(KEY)) element.sync?.();
          };
          const restore = () => {
            try {
              show(choice(localStorage.getItem(KEY)));
            } catch {
              // Keep a page-local choice when storage is disabled.
            }
          };
          const whole = new CSSStyleSheet();
          whole.replaceSync(
            ':root:active-view-transition-type(color-scheme){view-transition-name:root!important}' +
              ':root:active-view-transition-type(color-scheme) *{view-transition-name:none!important}');
          document.adoptedStyleSheets.push(whole);
          const moves = matchMedia('(prefers-reduced-motion: no-preference)');
          customElements.define(KEY, class extends HTMLElement {
            constructor() {
              super();
              this.addEventListener('click', event => {
                if (event.target.closest('button')) {
                  this.#choose(ORDER[(ORDER.indexOf(current()) + 1) % ORDER.length]);
                }
              });
              this.addEventListener('change', event => {
                if (event.target.matches('select')) this.#choose(event.target.value);
              });
            }
            #choose(next) {
              try {
                if (next === 'system' && ORDER[0] === 'system') localStorage.removeItem(KEY);
                else localStorage.setItem(KEY, next);
              } catch {
                // Storage can be unavailable; the choice then lasts for this page only.
              }
              const update = () => show(next);
              if ('animated' in this.dataset && moves.matches) {
                document.startViewTransition({update, types: ['color-scheme']});
              } else update();
            }
            connectedCallback() {
              this.sync();
            }
            sync() {
              const select = this.querySelector('select');
              if (select) select.value = current();
              else this.querySelector('button').ariaLabel =
                this.getAttribute('data-label-' + current());
            }
          });
          restore();
          addEventListener('pageshow', event => { if (event.persisted) restore(); });
          addEventListener('storage', event => {
            if (event.key === KEY || event.key === null) restore();
          });
          """)
  public static native void defineColorScheme(JSObject host);

  /// Names the control of the picker `host` after the current choice.
  @JS(
      args = {"host"},
      value = "host.sync();")
  public static native void syncColorScheme(JSObject host);

  @JS(
      args = {"node"},
      value = "node.requestClose();")
  public static native void requestClose(JSObject node);
}
