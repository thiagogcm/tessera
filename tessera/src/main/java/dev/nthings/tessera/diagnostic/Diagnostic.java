package dev.nthings.tessera.diagnostic;

import java.io.Serializable;
import org.jspecify.annotations.Nullable;

/// One authoring error. `rule` is a stable kebab-case code, `message` says what is wrong, `fix` how
/// to correct it, and `location` where it happened. For a duplicate, `firstOccurrence` identifies
/// the earlier declaration when known.
public record Diagnostic(
    String rule, String message, String fix, Location location, @Nullable Location firstOccurrence)
    implements Serializable {
  /// An error with a single location.
  public Diagnostic(String rule, String message, String fix, Location location) {
    this(rule, message, fix, location, null);
  }

  /// Formats the rule, contextual locations, message and suggested correction.
  public String format() {
    var where = location.describe();
    var first = firstOccurrence == null ? "" : firstOccurrence.describe();
    return "["
        + rule
        + "] "
        + (where.isEmpty() ? "" : where + ": ")
        + message
        + (first.isEmpty() || first.equals(where) ? "" : "\n  First occurrence: " + first)
        + "\n  Fix: "
        + fix;
  }
}
