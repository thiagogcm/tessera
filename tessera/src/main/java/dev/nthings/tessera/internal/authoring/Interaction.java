package dev.nthings.tessera.internal.authoring;

import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/// What an element does in a browser root: the action of its click, and the value or checked state
/// that the application controls, each with the consumer of the user's edits.
public record Interaction(
    @Nullable Runnable click, @Nullable Bound<String> value, @Nullable Bound<Boolean> checked) {

  public static final Interaction NONE = new Interaction(null, null, null);

  /// A controlled property and the consumer of its edits.
  public record Bound<T>(T state, Consumer<T> edit) {}

  public Interaction withClick(Runnable click) {
    return new Interaction(click, value, checked);
  }

  public Interaction withValue(String value, Consumer<String> edit) {
    return new Interaction(click, new Bound<>(value, edit), checked);
  }

  public Interaction withChecked(boolean checked, Consumer<Boolean> edit) {
    return new Interaction(click, value, new Bound<>(checked, edit));
  }

  /// `authored` with the bound properties as the control's initial state.
  public InitialControl initial(InitialControl authored) {
    var initial = value == null ? authored : authored.withValue(value.state());
    return checked == null ? initial : initial.withChecked(checked.state());
  }
}
