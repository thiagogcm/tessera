package dev.nthings.tessera.browser.event;

/// Typed key identifying a native browser event channel and the [BrowserEvent] subtype its handlers
/// receive. Use constants from [Events] or [Events#custom(String)].
///
/// @param <E> event subtype delivered to handlers
public final class EventType<E extends BrowserEvent> {
  private final String name;
  private final Class<E> type;

  EventType(String name, Class<E> type) {
    if (name.isBlank()) {
      throw new IllegalArgumentException("An event type must not be blank");
    }
    this.name = name;
    this.type = type;
  }

  /// The native DOM event name, such as `click`, `keydown`, or `input`.
  public String name() {
    return name;
  }

  /// Returns `event` as the subtype this key delivers. Throws ClassCastException for another one.
  public E cast(BrowserEvent event) {
    return type.cast(event);
  }

  @Override
  public String toString() {
    return name;
  }
}
