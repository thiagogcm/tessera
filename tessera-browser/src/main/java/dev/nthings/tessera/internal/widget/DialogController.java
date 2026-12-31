package dev.nthings.tessera.internal.widget;

import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.internal.dom.Dom;
import dev.nthings.tessera.internal.dom.WidgetDom;
import dev.nthings.tessera.internal.mount.MountedRoot;
import dev.nthings.tessera.internal.mount.WidgetBinding;
import dev.nthings.tessera.internal.mount.WidgetController;
import org.graalvm.webimage.api.JSObject;
import org.jspecify.annotations.Nullable;

/// Opens and closes a native dialog for its live adapter, and returns focus when it closes.
public final class DialogController extends WidgetController {

  /// What the adapter configured.
  ///
  /// - `modal`: whether an opening is modal.
  /// - `open`: the open state the application owns, or `null` when the browser owns it.
  /// - `opened`: whether the portable dialog was authored open.
  /// - `fallback`: what takes focus when the opener cannot.
  /// - `opening`, `dismissal`: the application's handlers of the two requests.
  public record Binding(
      boolean modal,
      @Nullable Boolean open,
      boolean opened,
      @Nullable ElementRef fallback,
      Runnable opening,
      Runnable dismissal)
      implements WidgetBinding {

    @Override
    public WidgetController create(JSObject node, MountedRoot root) {
      return new DialogController(node, root, this);
    }
  }

  private Binding binding;

  /// What had focus when the dialog opened, or the invoker that requested it, until focus returns.
  private @Nullable JSObject opener;

  /// Whether the dialog closed otherwise than through its binding, until the `close` event, which
  /// the browser dispatches in a later task, reports the dismissal.
  private boolean dismissed;

  DialogController(JSObject node, MountedRoot root, Binding binding) {
    super(node, root);
    this.binding = binding;
    listen(node, "beforetoggle", this::beforeToggle);
    listen(node, "command", this::command);
    listen(node, "cancel", this::cancel);
    listen(node, "close", _ -> closed());
    // The portable `open` attribute shows a dialog without moving focus into it, unlike `show()`.
    if (binding.open() == null && binding.opened()) {
      Dom.attribute(node, "open", "");
    }
  }

  @Override
  protected void update(WidgetBinding next) {
    binding = (Binding) next;
    var open = binding.open();
    // A dismissal reaches the application first; the render it requests then applies the answer.
    if (open == null || dismissed || open == Dom.flag(node, "open")) {
      return;
    }
    if (open) {
      show();
    } else {
      Dom.closeDialog(node);
      returnFocus();
    }
  }

  private void beforeToggle(JSObject event) {
    var closedByBinding = Boolean.FALSE.equals(binding.open());
    if (Dom.string(event, "newState").equals("closed")) {
      dismissed = !closedByBinding;
    } else if (closedByBinding) {
      Dom.preventDefault(event);
    } else if (opener == null) {
      opener = Dom.activeElement();
    }
  }

  /// Opens in the binding's mode, and leaves the open state of a bound dialog to the application.
  private void command(JSObject event) {
    if (Dom.flag(event, "defaultPrevented")) {
      return;
    }
    var open = Dom.flag(node, "open");
    switch (Dom.string(event, "command")) {
      case "show-modal" -> {
        if (!open) {
          Dom.preventDefault(event);
          opener = Dom.object(event, "source");
          if (binding.open() == null) {
            show();
          } else {
            root.update(binding.opening()).run();
          }
        }
      }
      case "close" -> {
        if (open) {
          requestDismissal(event);
        }
      }
      default -> {}
    }
  }

  /// Asks the application to dismiss a bound dialog instead of letting the browser close it.
  private void requestDismissal(JSObject event) {
    if (binding.open() != null) {
      Dom.preventDefault(event);
      root.update(binding.dismissal()).run();
    }
  }

  private void show() {
    if (binding.modal()) {
      Dom.showModal(node);
    } else {
      Dom.show(node);
    }
  }

  private void cancel(JSObject event) {
    if (Dom.flag(event, "cancelable") && !Dom.flag(event, "defaultPrevented")) {
      requestDismissal(event);
    }
  }

  private void closed() {
    if (dismissed) {
      dismissed = false;
      if (!Dom.flag(node, "open")) {
        returnFocus();
      }
      root.update(binding.dismissal()).run();
    }
  }

  /// Completes the browser's own focus return after the dialog closed. When focus is still in the
  /// dialog or on the document, because the dialog opened with nothing focused or its opener is
  /// gone, disabled or in a menu that closed, focuses the first of these that can take focus: the
  /// opener, the button of its menu, the fallback. Focus that moved elsewhere stays there.
  private void returnFocus() {
    var target = opener;
    opener = null;
    var active = Dom.activeElement();
    if (!Dom.noFocus(active) && !WidgetDom.contains(node, active)) {
      // Native dismissal restores focus without scrolling. A resize while the dialog was
      // open can leave the opener outside the viewport or a nested scroller.
      if (target != null && Dom.same(active, target)) {
        Dom.scrollIntoView(target);
      }
      return;
    }
    if (target != null
        && !Dom.noFocus(target)
        && (takesFocus(target) || takesFocus(WidgetDom.menuButton(target)))) {
      return;
    }
    var fallback = binding.fallback();
    takesFocus(fallback == null ? null : root.find(fallback));
  }

  /// Focuses `target`, if any, and returns whether it took the focus.
  private static boolean takesFocus(@Nullable JSObject target) {
    if (target == null) {
      return false;
    }
    Dom.focus(target);
    return Dom.same(Dom.activeElement(), target);
  }

  /// A removed dialog gets no focus return from the browser. One that never opened, because the
  /// application declined the request, has none to give.
  @Override
  protected void dispose() {
    var open = Dom.flag(node, "open");
    if (open) {
      Dom.closeDialog(node);
    }
    if (open || dismissed) {
      returnFocus();
    }
  }
}
