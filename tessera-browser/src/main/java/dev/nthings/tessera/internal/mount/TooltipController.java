package dev.nthings.tessera.internal.mount;

import dev.nthings.tessera.internal.dom.Dom;
import dev.nthings.tessera.internal.dom.WidgetDom;
import java.util.ArrayList;
import java.util.List;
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

  /// The listeners that only a shown tooltip needs: the pointer over it and the Escape key.
  private final List<JSObject> showing = new ArrayList<>();

  private @Nullable JSObject timer;
  private boolean overTrigger;
  private boolean overPopup;
  private boolean focused;
  private boolean dismissed;

  TooltipController(JSObject node, MountedRoot root) {
    super(node, root);
    popup = WidgetDom.tooltip(root.host(), node);
    listen(
        node,
        "pointerenter",
        refreshing(event -> overTrigger |= !Dom.string(event, "pointerType").equals("touch")));
    listen(node, "pointerleave", refreshing(_ -> overTrigger = false));
    listen(node, "focusin", refreshing(_ -> focused = true));
    listen(
        node,
        "focusout",
        refreshing(
            event -> focused = WidgetDom.contains(node, Dom.object(event, "relatedTarget"))));
    focused = WidgetDom.contains(node, Dom.activeElement());
    if (focused) {
      refresh();
    }
  }

  /// Follows the tooltip: a sibling of the element, so a commit can render it into another node.
  @Override
  protected void update(WidgetBinding binding) {
    var current = WidgetDom.tooltip(root.host(), node);
    if (!Dom.same(current, popup)) {
      stopListening();
      popup = current;
      overPopup = false;
      refresh();
    }
  }

  /// Runs `change`, then shows or hides the tooltip to match.
  private Consumer<JSObject> refreshing(Consumer<JSObject> change) {
    return event -> {
      change.accept(event);
      refresh();
    };
  }

  private void refresh() {
    timer = Dom.cancel(timer);
    if (overTrigger || overPopup || focused) {
      if (!dismissed) {
        show();
      }
    } else {
      dismissed = false;
      timer = Dom.timeout(LEAVE_DELAY, () -> root.run("Tooltip timer", this::hide));
    }
  }

  private void show() {
    Dom.showPopover(popup, node);
    if (showing.isEmpty()) {
      showing.add(listener(popup, "pointerenter", refreshing(_ -> overPopup = true)));
      showing.add(listener(popup, "pointerleave", refreshing(_ -> overPopup = false)));
      showing.add(listener(WidgetDom.document(), "keydown", this::dismiss));
    }
  }

  private void hide() {
    stopListening();
    Dom.hidePopover(popup);
  }

  private void stopListening() {
    showing.forEach(Dom::release);
    showing.clear();
  }

  /// Escape hides the tooltip even when another handler used the same key press.
  private void dismiss(JSObject event) {
    if (Dom.string(event, "key").equals("Escape")
        && !WidgetDom.reserved(event)
        && Dom.popoverOpen(popup)) {
      Dom.preventDefault(event);
      overPopup = false;
      dismissed = overTrigger || focused;
      timer = Dom.cancel(timer);
      hide();
    }
  }

  @Override
  protected void dispose() {
    timer = Dom.cancel(timer);
    stopListening();
  }
}
