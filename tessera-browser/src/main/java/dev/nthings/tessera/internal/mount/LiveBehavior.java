package dev.nthings.tessera.internal.mount;

import dev.nthings.tessera.core.TagName;
import dev.nthings.tessera.diagnostic.Location;
import dev.nthings.tessera.internal.diagnostic.DiagnosticSink;
import dev.nthings.tessera.internal.engine.LinkedNode;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/// Browser-owned payloads carried through the linked tree to reconciliation.
public sealed interface LiveBehavior {

  /// The handlers, controlled properties and widget of one element.
  record Bindings(
      Map<EventListener.Key, EventListener> events,
      ControlProperties controls,
      @Nullable WidgetBinding widget)
      implements LiveBehavior {
    static final Bindings NONE = new Bindings(Map.of(), ControlProperties.UNCONTROLLED, null);

    public Bindings {
      events =
          events.isEmpty() ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(events));
    }
  }

  /// Work that a placed effect starts once its marker is committed. It ends with the marker.
  record Reaction(Consumer<Lifetime> work) implements LiveBehavior {}

  static Bindings bindings(LinkedNode.Tag<LiveBehavior> tag) {
    return tag.payload() instanceof Bindings binding ? binding : Bindings.NONE;
  }

  /// The widget that drives the element of `tag`, or `null`: the one its live adapter bound, or the
  /// one that replaces the page script of a portable component that needs no adapter.
  static @Nullable WidgetBinding widget(LinkedNode.Tag<LiveBehavior> tag) {
    var bound = bindings(tag).widget();
    if (bound != null) {
      return bound;
    }
    var attributes = tag.attributes();
    if (attributes.containsKey("data-tessera-tooltip")) {
      return TooltipController::new;
    }
    if (attributes.containsKey("data-tessera-copy")) {
      return CopyController::new;
    }
    return tag.tag().equals(ColorSchemeController.HOST) ? ColorSchemeController::new : null;
  }

  static void validate(
      LiveBehavior payload,
      TagName tag,
      Map<String, String> attributes,
      Location location,
      DiagnosticSink reporter) {
    if (payload instanceof Bindings binding) {
      binding.controls().validate(tag, attributes, location, reporter, binding.events().values());
    }
  }
}
