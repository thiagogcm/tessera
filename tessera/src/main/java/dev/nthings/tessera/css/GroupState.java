package dev.nthings.tessera.css;

import java.util.List;
import java.util.stream.Collectors;

/// A match on any of the given states, sorted in cascade order.
record GroupState(Group group, List<State> states) implements Condition {

  /// The prelude that opens the nested rule, such as `:where(.g-row:hover:not(:where(:disabled)))
  /// &`.
  String prelude() {
    var selector =
        states.size() == 1
            ? states.getFirst().pseudoClasses()
            : states.stream()
                .map(State::pseudoClasses)
                .collect(Collectors.joining(", ", ":is(", ")"));
    return ":where(." + group.className() + selector + ") &";
  }
}
