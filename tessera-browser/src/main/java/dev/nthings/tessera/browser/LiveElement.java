package dev.nthings.tessera.browser;

import dev.nthings.tessera.browser.event.BrowserEvent;
import dev.nthings.tessera.browser.event.EventOption;
import dev.nthings.tessera.browser.event.EventType;
import dev.nthings.tessera.browser.event.Events;
import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.Element;
import dev.nthings.tessera.core.ParentElement;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.TagHost;
import dev.nthings.tessera.foundation.FluentBuilder;
import dev.nthings.tessera.internal.engine.Placement;
import dev.nthings.tessera.internal.mount.ControlProperties;
import dev.nthings.tessera.internal.mount.EventListener;
import dev.nthings.tessera.internal.mount.LiveBehavior;
import dev.nthings.tessera.internal.mount.WidgetBinding;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/// An element that handles any browser event or controls form properties one by one. A click
/// handler or a bound value needs no wrapper: see [TagElement#onClick(Runnable)] and
/// [TagElement#bindValue(String, Consumer)]. Where the element and this wrapper handle one event,
/// the element's handler runs first, and the options given here apply to both. Wrapping does not
/// change the original element, which stays valid for static pages; the live behavior belongs to
/// this wrapper. The host keeps its own attributes, styles and children; children added here follow
/// them.
///
/// ```java
/// LiveElement.of(Elements.textarea().bindValue(draft, text -> draft = text))
///     .on(Events.KEYDOWN, event -> submitOnEnter(event));
/// ```
public final class LiveElement
    implements Content, ParentElement<LiveElement>, FluentBuilder<LiveElement> {

  private static final EventListener.Key CLICK =
      EventListener.of(Events.CLICK, _ -> {}, null).key();

  private final TagElement host;
  private final Map<EventListener.Key, EventListener> events = new LinkedHashMap<>();
  private ControlProperties controls = ControlProperties.UNCONTROLLED;
  private @Nullable WidgetBinding widget;

  private LiveElement(TagElement host) {
    this.host = host;
  }

  /// Captures the current host and child list via [TagHost#toTagElement()]. Existing child objects
  /// stay shared. Wrap inside the render function to pick up new host settings on each render.
  public static LiveElement of(TagHost host) {
    return new LiveElement(host.toTagElement());
  }

  @Override
  public LiveElement self() {
    return this;
  }

  /// Runs `handler` synchronously when the browser dispatches `event` to the host, with optional
  /// native listener `options` ([EventOption#CAPTURE], [EventOption#PASSIVE], [EventOption#ONCE]).
  /// A handler for the same type and phase replaces the previous one. Re-rendering rebinds the
  /// current handler, so it may capture the state of the render that created it.
  ///
  /// On an input or textarea, one more [Events#INPUT] event follows the end of an IME composition,
  /// carrying the committed text: browsers dispatch the composition's own last `input` event while
  /// [ControlState#composing()][dev.nthings.tessera.browser.event.ControlState#composing()] is
  /// still true.
  public <E extends BrowserEvent> LiveElement on(
      EventType<E> event, Consumer<E> handler, EventOption... options) {
    return listen(EventListener.of(event, handler, null, options));
  }

  private LiveElement listen(EventListener listener) {
    events.put(listener.key(), listener);
    return this;
  }

  /// Runs `action` when the host is clicked and then renders the root again, as
  /// [TagElement#onClick(Runnable)] does. To handle a click without a render, use `on(Events.CLICK,
  /// handler)`.
  public LiveElement onClick(Runnable action) {
    host.onClick(action);
    return this;
  }

  /// Binds the current value of a value-editable input, textarea or single select to application
  /// state. Renders apply changes after attributes and children, and text writes wait for IME
  /// composition to finish. A user edit requests a render, so an edit the application does not
  /// accept into the bound value is reverted. The native reset default remains the one set at
  /// insertion.
  public LiveElement bindValue(String value) {
    controls = controls.withValue(value);
    return this;
  }

  /// Controls the live checked state of a checkbox or radio input; a user change the application
  /// does not accept is reverted. Another host reports `control-checked`.
  public LiveElement bindChecked(boolean checked) {
    controls = controls.withChecked(checked);
    return this;
  }

  /// Controls a multiple select. Pass no values to deselect every option.
  public LiveElement bindSelectedValues(String... values) {
    return bindSelectedValues(List.of(values));
  }

  /// Controls the selected options of a multiple select; an empty list deselects every option, and
  /// a user change the application does not accept is reverted. Another host reports
  /// `control-selection`.
  public LiveElement bindSelectedValues(List<String> values) {
    controls = controls.withSelectedValues(values);
    return this;
  }

  /// Reports the requested value on a native `input` event. The application can update its state
  /// and trigger a render to accept the edit.
  public LiveElement onValueChange(Consumer<String> handler) {
    return listen(
        EventListener.of(
            Events.INPUT,
            event -> handler.accept(event.control().value()),
            ControlProperties.Kind.VALUE));
  }

  /// Reports the checked state on a native `change` event from a checkbox or radio.
  public LiveElement onCheckedChange(Consumer<Boolean> handler) {
    return listen(
        EventListener.of(
            Events.CHANGE,
            event -> handler.accept(event.control().checked()),
            ControlProperties.Kind.CHECKED));
  }

  /// Reports the selected values of a multiple select in option order on a native `input` event.
  public LiveElement onSelectedValuesChange(Consumer<List<String>> handler) {
    return listen(
        EventListener.of(
            Events.INPUT,
            event -> handler.accept(event.control().selectedValues()),
            ControlProperties.Kind.SELECTION));
  }

  /// Adds `child` as the next child. Throws IllegalStateException for a void host.
  @Override
  public LiveElement child(Content child) {
    host.child(child);
    return this;
  }

  LiveElement widget(WidgetBinding binding) {
    widget = binding;
    return this;
  }

  @Override
  public Element intoElement() {
    return new LiveTree(capture(), this::still).intoElement();
  }

  /// The host without its handlers. A button that waits for them is disabled, and a bound control
  /// shows its state.
  private Content still() {
    var still = host.copy();
    if (events.containsKey(CLICK)) {
      still.onClick(() -> {});
    }
    var value = controls.value();
    if (value != null) {
      still.initialValue(value);
    }
    var checked = controls.checked();
    if (checked != null) {
      still.initialChecked(checked);
    }
    var selected = controls.selectedValues();
    if (selected != null) {
      still.initialSelectedValues(selected);
    }
    return still;
  }

  Placement.Host<LiveContext, LiveBehavior> capture() {
    return new Placement.Host<>(host, new LiveBehavior.Bindings(events, controls, widget));
  }
}
