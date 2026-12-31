package dev.nthings.tessera.internal.mount;

import dev.nthings.tessera.browser.event.BrowserEvent;
import dev.nthings.tessera.browser.event.EventOption;
import dev.nthings.tessera.browser.event.EventType;
import dev.nthings.tessera.internal.mount.ControlProperties.Kind;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/// Backend-facing: a Java event handler bound with the browser module's `LiveElement.on`, with its
/// native options and the form property it observes, if any.
public record EventListener(
    String type,
    Set<EventOption> options,
    Consumer<BrowserEvent> handler,
    @Nullable Kind observed) {

  /// Binds `handler` to `event`, whose name [EventType] has already checked is not blank.
  public static <E extends BrowserEvent> EventListener of(
      EventType<E> event, Consumer<E> handler, @Nullable Kind observed, EventOption... options) {
    return new EventListener(
        event.name(),
        Set.copyOf(List.of(options)),
        dispatched -> handler.accept(event.cast(dispatched)),
        observed);
  }

  /// This listener followed by `next`, registered with the options of `next`.
  public EventListener andThen(EventListener next) {
    return new EventListener(
        type,
        next.options,
        handler.andThen(next.handler),
        observed == null ? next.observed : observed);
  }

  /// The listener's identity on its element: one listener per type and phase, as with
  /// `addEventListener`.
  public Key key() {
    return new Key(type, options.contains(EventOption.CAPTURE));
  }

  /// Native listener identity: the exact event type and capture phase.
  public record Key(String type, boolean capture) {}
}
