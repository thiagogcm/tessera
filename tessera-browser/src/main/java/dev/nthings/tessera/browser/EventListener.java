package dev.nthings.tessera.browser;

import dev.nthings.tessera.browser.ControlProperties.Kind;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/// Backend-facing: a Java event handler bound with [LiveElement#on], with its native options and
/// the form property it observes, if any.
record EventListener(
    String type, Set<EventOption> options, Consumer<NativeEvent> handler, @Nullable Kind observed) {

  /// Binds `handler` to `event`, whose name [EventType] has already checked is not blank.
  static <E extends BrowserEvent> EventListener of(
      EventType<E> event, Consumer<E> handler, @Nullable Kind observed, EventOption... options) {
    return new EventListener(
        event.name(),
        Set.copyOf(List.of(options)),
        dispatched -> handler.accept(event.adapt(dispatched)),
        observed);
  }

  /// The listener's identity on its element: one listener per type and phase, as with
  /// `addEventListener`.
  Key key() {
    return new Key(type, options.contains(EventOption.CAPTURE));
  }

  /// Native listener identity: the exact event type and capture phase.
  record Key(String type, boolean capture) {}
}
