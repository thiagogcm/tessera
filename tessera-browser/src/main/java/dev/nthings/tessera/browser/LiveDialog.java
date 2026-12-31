package dev.nthings.tessera.browser;

import dev.nthings.tessera.components.Button;
import dev.nthings.tessera.components.Drawer;
import dev.nthings.tessera.components.Modal;
import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.foundation.FluentBuilder;
import dev.nthings.tessera.internal.authoring.AuthoringAccess;
import dev.nthings.tessera.internal.components.WidgetBridge;
import dev.nthings.tessera.internal.widget.DialogController;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/// Adapts a native dialog or drawer to browser-owned or application-owned open state.
public final class LiveDialog extends BuiltinLiveComponent implements FluentBuilder<LiveDialog> {

  /// The native operation used to open the dialog.
  public enum Mode {
    MODAL,
    NON_MODAL
  }

  private final Content dialog;
  private final Function<String, Button> trigger;
  private @Nullable Mode mode;
  private @Nullable Boolean open;
  private @Nullable ElementRef fallback;
  private Runnable opening = () -> {};
  private Runnable dismissal = () -> {};

  private LiveDialog(Content dialog, Function<String, Button> trigger) {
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
  Content still() {
    return dialog;
  }

  @Override
  Content expand(LiveContext context) {
    var portable = WidgetBridge.scope(dialog);
    return new WidgetScope(
        portable,
        scope -> {
          var host = portable.expand(scope);
          // The controller opens a dialog authored open, so the host never carries the attribute.
          var opened = AuthoringAccess.get().tag(host).attributes.remove("open") != null;
          var modal = mode == null ? !opened : mode == Mode.MODAL;
          return LiveElement.of(host)
              .widget(
                  new DialogController.Binding(modal, open, opened, fallback, opening, dismissal));
        });
  }
}
