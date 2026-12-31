package dev.nthings.tessera.browser;

import dev.nthings.tessera.components.Button;
import dev.nthings.tessera.components.Drawer;
import dev.nthings.tessera.components.Modal;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.foundation.FluentBuilder;
import dev.nthings.tessera.internal.authoring.AuthoringAccess;
import dev.nthings.tessera.internal.components.WidgetBridge;
import java.util.function.Function;
import org.graalvm.webimage.api.JSObject;
import org.jspecify.annotations.Nullable;

/// Adapts a native dialog or drawer to browser-owned or application-owned open state.
public final class LiveDialog extends BuiltinLiveComponent implements FluentBuilder<LiveDialog> {

  /// The native operation used to open the dialog.
  public enum Mode {
    MODAL,
    NON_MODAL
  }

  private final IntoElement dialog;
  private final Function<String, Button> trigger;
  private @Nullable Mode mode;
  private @Nullable Boolean open;
  private @Nullable ElementRef fallback;
  private Runnable opening = () -> {};
  private Runnable dismissal = () -> {};

  private LiveDialog(IntoElement dialog, Function<String, Button> trigger) {
    this.dialog = dialog;
    this.trigger = trigger;
  }

  /// Adapts the portable modal. An authored `opened()` initializes non-modal state.
  public static LiveDialog of(Modal modal) {
    return new LiveDialog(modal, modal::triggerButton);
  }

  /// Adapts the portable drawer.
  public static LiveDialog of(Drawer drawer) {
    return new LiveDialog(drawer, drawer::triggerButton);
  }

  @Override
  public LiveDialog self() {
    return this;
  }

  /// Chooses modal or non-modal openings; a change applies from the next one. Defaults to modal for
  /// a closed portable dialog.
  public LiveDialog mode(Mode mode) {
    this.mode = mode;
    return this;
  }

  /// Supplies the current open state. A dismissal stays accepted when the application supplies
  /// false.
  public LiveDialog bindOpen(boolean open) {
    this.open = open;
    return this;
  }

  /// Creates a button that invokes this dialog. In bound mode, it requests an open-state update.
  public Button triggerButton(String label) {
    return trigger.apply(label);
  }

  /// Receives an opening request from an invoker while a bound dialog is closed.
  public LiveDialog onOpenRequest(Runnable handler) {
    opening = handler;
    return this;
  }

  /// Receives a native dismissal request. After the callback the root reconciles the bound state.
  public LiveDialog onDismiss(Runnable handler) {
    dismissal = handler;
    return this;
  }

  /// Sets a focus target for when the dialog closes and its opener cannot take focus: the opener
  /// was removed or disabled, or the dialog opened while nothing had focus, as from a timer.
  public LiveDialog focusFallback(ElementRef target) {
    fallback = target;
    return this;
  }

  @Override
  LiveContent expand(LiveContext context) {
    var portable = WidgetBridge.scope(dialog);
    return new WidgetScope(
        portable,
        scope -> {
          var host = portable.expand(scope);
          // The controller opens a dialog authored open, so the host never carries the attribute.
          var opened = AuthoringAccess.get().tag(host).attributes.remove("open") != null;
          var openingMode = mode != null ? mode : opened ? Mode.NON_MODAL : Mode.MODAL;
          return LiveElement.of(host)
              .widget(new Binding(openingMode, open, opened, fallback, opening, dismissal));
        });
  }

  /// `opened` is whether the portable dialog was authored open.
  private record Binding(
      Mode mode,
      @Nullable Boolean open,
      boolean opened,
      @Nullable ElementRef fallback,
      Runnable opening,
      Runnable dismissal)
      implements WidgetBinding {
    @Override
    public WidgetController create(JSObject node, BrowserRoot root) {
      return new Controller(node, root, this);
    }
  }

  private static final class Controller extends WidgetController {
    private Binding binding;

    /// What had focus when the dialog opened, or the invoker that requested it, until focus
    /// returns.
    private @Nullable JSObject opener;

    /// Whether the dialog closed otherwise than through its binding, until the `close` event, which
    /// the browser dispatches in a later task, reports the dismissal.
    private boolean dismissed;

    Controller(JSObject node, BrowserRoot root, Binding binding) {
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
    void update(WidgetBinding next) {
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
      if (binding.mode() == Mode.MODAL) {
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
      takesFocus(fallback == null ? null : root.findReference(fallback));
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
    void dispose() {
      var open = Dom.flag(node, "open");
      if (open) {
        Dom.closeDialog(node);
      }
      if (open || dismissed) {
        returnFocus();
      }
    }
  }
}
