package dev.nthings.tessera.browser;

import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.TagHost;
import dev.nthings.tessera.foundation.FluentBuilder;
import dev.nthings.tessera.internal.authoring.AuthoringAccess;
import dev.nthings.tessera.internal.engine.Placement;
import dev.nthings.tessera.visualization.LinkedSelection;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/// A portable host element with live behavior: Java event handlers, controlled form properties and
/// live children. Wrapping does not change the portable element, which stays valid for static
/// pages; the live behavior belongs to this wrapper. The host keeps its own attributes, styles and
/// children; children added here follow them.
///
/// ```java
/// LiveElement.of(Button.of("Save")).onClick(root.update(this::save));
/// LiveElement.of(Forms.input("name", InputType.TEXT)).bindValue(name).onValueChange(value -> name = value);
/// ```
public final class LiveElement implements LiveContent, FluentBuilder<LiveElement> {

  private final TagElement host;
  private final Map<EventListener.Key, EventListener> events = new LinkedHashMap<>();
  private ControlProperties controls = ControlProperties.UNCONTROLLED;
  private @Nullable WidgetBinding widget;
  private final List<Placement<LiveContext, LiveBehavior>> children = new ArrayList<>();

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
  /// [ControlState#composing()] is still true.
  public <E extends BrowserEvent> LiveElement on(
      EventType<E> event, Consumer<E> handler, EventOption... options) {
    return listen(EventListener.of(event, handler, null, options));
  }

  private LiveElement listen(EventListener listener) {
    events.put(listener.key(), listener);
    return this;
  }

  /// Runs `handler` synchronously when the host is clicked, within the click's user activation, so
  /// it may open a modal dialog.
  public LiveElement onClick(Runnable handler) {
    return on(Events.CLICK, _ -> handler.run());
  }

  /// Link focus and hover on this mark to other views. Leaves activation and pinned selection to
  /// the caller. Clear the selection's previews before filtering out interactive marks. Installs
  /// the pointerenter, pointerleave, pointercancel, focus and blur handlers.
  public <K> LiveElement highlight(BrowserRoot root, LinkedSelection<K> selection, K key) {
    Consumer<Runnable> preview =
        change -> {
          var before = selection.highlighted();
          change.run();
          if (!before.equals(selection.highlighted())) {
            root.invalidate();
          }
        };
    return on(
            Events.POINTERENTER,
            event -> {
              if (!event.pointerType().equals("touch")) {
                preview.accept(() -> selection.hover(key));
              }
            })
        .on(Events.POINTERLEAVE, _ -> preview.accept(() -> selection.leave(key)))
        .on(Events.POINTERCANCEL, _ -> preview.accept(() -> selection.leave(key)))
        .on(Events.FOCUS, _ -> preview.accept(() -> selection.focus(key)))
        .on(Events.BLUR, _ -> preview.accept(() -> selection.blur(key)));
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

  /// Adds portable `child` as the next child. Throws IllegalStateException for a void host.
  public LiveElement child(IntoElement child) {
    return append(new Placement.Portable<>(child.intoElement()));
  }

  /// Adds live `child` as the next child. Throws IllegalStateException for a void host.
  public LiveElement child(LiveContent child) {
    return append(LiveTree.capture(child));
  }

  /// Adds a text child, escaped on output.
  public LiveElement text(String text) {
    return child(Elements.text(text));
  }

  /// Adds portable children in order.
  public LiveElement children(IntoElement first, IntoElement... rest) {
    child(first);
    for (var child : rest) {
      child(child);
    }
    return this;
  }

  /// Adds each live child in order.
  public LiveElement children(LiveContent... children) {
    for (var child : children) {
      append(LiveTree.capture(child));
    }
    return this;
  }

  /// Adds each live child in iteration order.
  public LiveElement children(Collection<? extends LiveContent> children) {
    for (var child : children) {
      append(LiveTree.capture(child));
    }
    return this;
  }

  /// Adds each live child from `stream` in order. The stream is consumed.
  public LiveElement children(Stream<? extends LiveContent> stream) {
    stream.sequential().forEachOrdered(this::child);
    return this;
  }

  private LiveElement append(Placement<LiveContext, LiveBehavior> child) {
    AuthoringAccess.get().tag(host).requireChildren();
    children.add(child);
    return this;
  }

  LiveElement widget(WidgetBinding binding) {
    widget = binding;
    return this;
  }

  @Override
  public LiveTree intoLiveTree() {
    return new LiveTree(capture());
  }

  Placement.Host<LiveContext, LiveBehavior> capture() {
    return new Placement.Host<>(
        host, children, new LiveBehavior.Bindings(events, controls, widget));
  }
}
