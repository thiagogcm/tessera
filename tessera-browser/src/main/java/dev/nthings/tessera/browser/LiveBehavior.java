package dev.nthings.tessera.browser;

import dev.nthings.tessera.core.TagName;
import dev.nthings.tessera.diagnostic.Location;
import dev.nthings.tessera.internal.diagnostic.DiagnosticSink;
import dev.nthings.tessera.internal.engine.LinkedNode;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/// Browser-owned payloads carried through the linked tree to reconciliation.
sealed interface LiveBehavior {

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

  record Reaction(Effect effect) implements LiveBehavior {}

  static Bindings bindings(LinkedNode.Tag<LiveBehavior> tag) {
    return tag.payload() instanceof Bindings binding ? binding : Bindings.NONE;
  }

  /// The widget that drives the element of `tag`, or `null`: the one its live adapter bound, or the
  /// tooltip of any element configured with `TagElement.tooltip`.
  static @Nullable WidgetBinding widget(LinkedNode.Tag<LiveBehavior> tag) {
    var bound = bindings(tag).widget();
    return bound == null && tag.attributes().containsKey("data-tessera-tooltip")
        ? TooltipController::new
        : bound;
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
