package dev.nthings.tessera.browser;

import java.util.function.Consumer;
import org.graalvm.webimage.api.JSObject;
import org.jspecify.annotations.Nullable;

/// Shows an element's tooltip while the element is hovered or focused, or the tooltip is hovered.
/// Leaving waits a moment, so the pointer can move onto the tooltip; Escape dismisses it until the
/// element is left. The browser-root counterpart of the static `tessera-tooltip` script: it drives
/// every element configured with `TagElement.tooltip`, whose tooltip is the popover that its
/// `data-tessera-tooltip` attribute names.
final class TooltipController extends WidgetController {
  private static final int LEAVE_DELAY = 120;

  private JSObject popup;

  private @Nullable JSObject timer;
  private boolean overTrigger;
  private boolean overPopup;
  private boolean focused;
  private boolean dismissed;

  TooltipController(JSObject node, BrowserRoot root) {
    super(node, root);
    popup = WidgetDom.tooltip(node);
    on(
        node,
        "pointerenter",
        event -> overTrigger = !Dom.string(event, "pointerType").equals("touch"));
    on(node, "pointerleave", _ -> overTrigger = false);
    on(node, "focusin", _ -> focused = true);
    on(
        node,
        "focusout",
        event -> focused = WidgetDom.contains(node, Dom.object(event, "relatedTarget")));
    listenPopup();
    listen(WidgetDom.document(), "keydown", this::dismiss);
    focused = WidgetDom.contains(node, Dom.activeElement());
    if (focused) {
      refresh();
    }
  }

  /// Follows the tooltip: a sibling of the element, so a commit can render it into another node.
  @Override
  void update(WidgetBinding binding) {
    var current = WidgetDom.tooltip(node);
    if (!Dom.same(current, popup)) {
      popup = current;
      overPopup = false;
      listenPopup();
      refresh();
    }
  }

  private void listenPopup() {
    var current = popup;
    // A node the tooltip left can now show other content.
    on(current, "pointerenter", _ -> overPopup = Dom.same(current, popup));
    on(current, "pointerleave", _ -> overPopup = false);
  }

  /// Runs `change` on each `type` event of `target`, then shows or hides the tooltip to match.
  private void on(JSObject target, String type, Consumer<JSObject> change) {
    listen(
        target,
        type,
        event -> {
          change.accept(event);
          refresh();
        });
  }

  private void refresh() {
    timer = Dom.cancel(timer);
    if (overTrigger || overPopup || focused) {
      if (!dismissed) {
        // The source makes the element the implicit anchor that positions the tooltip beside it.
        Dom.showPopover(popup, node);
      }
    } else {
      dismissed = false;
      timer = Dom.timeout(LEAVE_DELAY, () -> Dom.hidePopover(popup));
    }
  }

  private void dismiss(JSObject event) {
    if (Dom.string(event, "key").equals("Escape")
        && !WidgetDom.skip(event)
        && Dom.popoverOpen(popup)) {
      Dom.preventDefault(event);
      dismissed = true;
      overPopup = false;
      timer = Dom.cancel(timer);
      Dom.hidePopover(popup);
    }
  }

  @Override
  void dispose() {
    timer = Dom.cancel(timer);
  }
}
