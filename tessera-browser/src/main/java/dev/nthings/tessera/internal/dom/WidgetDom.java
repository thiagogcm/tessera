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

  @JS(
      args = {"node"},
      value = "node.requestClose();")
  public static native void requestClose(JSObject node);
}
