package dev.nthings.tessera.css;

/// A [State] of an enclosing [Group], from [Group#state(State)].
record GroupState(Group group, State state) implements Condition {

  /// The prelude that opens the nested rule, such as `:where(.g-row:hover:not(:where(:disabled)))
  /// &`.
  String prelude() {
    return ":where(." + group.className() + state.pseudoClasses() + ") &";
  }
}
