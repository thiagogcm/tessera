package dev.nthings.tessera.css;

import java.util.EnumSet;
import java.util.List;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/// One or more states on the element itself or a named ancestor.
record StateMatch(@Nullable Group group, List<State> states) implements Condition {
  static List<State> ordered(State first, State... others) {
    return List.copyOf(EnumSet.of(first, others));
  }

  static String selector(List<State> states) {
    return states.size() == 1
        ? states.getFirst().pseudoClasses()
        : states.stream().map(State::pseudoClasses).collect(Collectors.joining(", ", ":is(", ")"));
  }

  String prelude() {
    var selector = selector(states);
    return group == null ? "&" + selector : ":where(." + group.className() + selector + ") &";
  }
}
