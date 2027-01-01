package dev.nthings.tessera.internal.dom;

import dev.nthings.tessera.internal.authoring.SchemePicker;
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

  /// Installs the picker on pages without a static picker. Its first host supplies the choices.
  @JS.Coerce
  @JS(
      args = {"host"},
      value =
          """
          if (customElements.get("tessera-color-scheme")) return;
          const picker = host.querySelector('select');
          const order = picker
            ? Array.from(picker.options, option => option.value)
            : Object.keys(host.dataset).filter(name => name.startsWith('label'))
                .map(name => name.slice('label'.length).toLowerCase());
          """
              + SchemePicker.INSTALL
              + "(order);")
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
