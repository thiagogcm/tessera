package dev.nthings.tessera.internal.mount;

import dev.nthings.tessera.core.HtmlTag;
import dev.nthings.tessera.core.TagName;
import dev.nthings.tessera.diagnostic.Location;
import dev.nthings.tessera.internal.authoring.BundledBehavior;
import dev.nthings.tessera.internal.authoring.ControlValues;
import dev.nthings.tessera.internal.diagnostic.DiagnosticSink;
import dev.nthings.tessera.internal.engine.ControlSemantics;
import dev.nthings.tessera.internal.engine.LinkedNode;
import dev.nthings.tessera.internal.mount.EventListener.Kind;
import java.util.Collection;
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
      ControlValues controls,
      @Nullable WidgetBinding widget,
      boolean tooltip)
      implements LiveBehavior {
    public static final Bindings NONE = new Bindings(Map.of(), ControlValues.NONE, null, false);

    boolean hasWidgets() {
      return widget != null || tooltip;
    }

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

  static @Nullable WidgetBinding portable(@Nullable BundledBehavior behavior) {
    return switch (behavior) {
      case COPY -> CopyController::new;
      case COLOR_SCHEME -> ColorSchemeController::new;
      case null, default -> null;
    };
  }

  static void validate(
      Bindings binding,
      TagName tag,
      Map<String, String> attributes,
      Location location,
      DiagnosticSink reporter) {
    var listeners = binding.events().values();
    var controls = binding.controls();
    var multiple = attributes.containsKey("multiple");
    if ((controls.value() != null || observes(listeners, Kind.VALUE))
        && !ControlSemantics.hasEditableValue(tag, attributes)) {
      reporter.report(
          location,
          "control-value",
          "Live value handling requires a value-editable input, textarea or single select",
          "Use a compatible input or textarea, or bind selected values on a multiple select.");
    }
    if ((controls.checked() != null || observes(listeners, Kind.CHECKED))
        && !ControlSemantics.isCheckable(tag, attributes)) {
      reporter.report(
          location,
          "control-checked",
          "Live checked state requires a checkbox or radio input",
          "Attach bindChecked or onCheckedChange to a checkable input.");
    }
    if ((controls.selectedValues() != null || observes(listeners, Kind.SELECTION))
        && !(tag == HtmlTag.SELECT && multiple)) {
      reporter.report(
          location,
          "control-selection",
          "Live selected values require a multiple select",
          "Use bindValue or onValueChange for a single select, or enable multiple selection.");
    }
  }

  private static boolean observes(Collection<EventListener> listeners, Kind kind) {
    return listeners.stream().anyMatch(listener -> listener.observed() == kind);
  }
}
