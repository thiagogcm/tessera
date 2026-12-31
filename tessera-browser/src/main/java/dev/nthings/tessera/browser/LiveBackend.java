package dev.nthings.tessera.browser;

import dev.nthings.tessera.browser.event.Events;
import dev.nthings.tessera.core.TagName;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.diagnostic.Location;
import dev.nthings.tessera.internal.authoring.BackendContent;
import dev.nthings.tessera.internal.authoring.Interaction;
import dev.nthings.tessera.internal.diagnostic.DiagnosticSink;
import dev.nthings.tessera.internal.engine.Placement;
import dev.nthings.tessera.internal.live.ViewRenderer;
import dev.nthings.tessera.internal.mount.ControlProperties;
import dev.nthings.tessera.internal.mount.EventListener;
import dev.nthings.tessera.internal.mount.LiveBehavior;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/// Lowers the live content of `root`.
record LiveBackend(BrowserRoot root) implements ViewRenderer.Backend<LiveContext, LiveBehavior> {

  @Override
  public LiveContext context(ViewContext base) {
    return new RootContext(base, root);
  }

  @Override
  public @Nullable Placement<LiveContext, LiveBehavior> placement(BackendContent content) {
    return content instanceof LiveTree live ? live.node() : null;
  }

  /// Adds the element's own interaction to the bindings of the [LiveElement] around it. Where both
  /// handle one event, the element's handler runs first.
  @Override
  public LiveBehavior interact(
      Interaction interaction, @Nullable LiveBehavior payload, LiveContext context) {
    var added = payload instanceof LiveBehavior.Bindings bindings ? bindings : null;
    var events =
        new LinkedHashMap<EventListener.Key, EventListener>(
            added == null ? Map.of() : added.events());
    var controls = added == null ? ControlProperties.UNCONTROLLED : added.controls();
    var click = interaction.click();
    if (click != null) {
      listen(events, EventListener.of(Events.CLICK, _ -> root.update(click).run(), null));
    }
    var value = interaction.value();
    if (value != null) {
      controls = controls.withValue(value.state());
      listen(
          events,
          EventListener.of(
              Events.INPUT,
              event -> {
                var control = event.control();
                if (!control.composing()) {
                  value.edit().accept(control.value());
                }
              },
              ControlProperties.Kind.VALUE));
    }
    var checked = interaction.checked();
    if (checked != null) {
      controls = controls.withChecked(checked.state());
      listen(
          events,
          EventListener.of(
              Events.CHANGE,
              event -> checked.edit().accept(event.control().checked()),
              ControlProperties.Kind.CHECKED));
    }
    return new LiveBehavior.Bindings(events, controls, added == null ? null : added.widget());
  }

  private static void listen(Map<EventListener.Key, EventListener> events, EventListener own) {
    events.merge(own.key(), own, (added, first) -> first.andThen(added));
  }

  @Override
  public void validate(
      LiveBehavior payload,
      TagName tag,
      Map<String, String> attributes,
      Location location,
      DiagnosticSink reporter) {
    LiveBehavior.validate(payload, tag, attributes, location, reporter);
  }
}
