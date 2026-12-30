package dev.nthings.tessera.diagnostic;

import java.io.Serializable;
import org.jspecify.annotations.Nullable;

/// One authoring issue. `rule` is a stable kebab-case code, `message` says what is wrong, `fix` how
/// to correct it, and `location` where it happened. For a duplicate, `firstOccurrence` identifies
/// the earlier declaration when known.
public record Diagnostic(
    String rule,
    String message,
    String fix,
    Location location,
    @Nullable Location firstOccurrence,
    Severity severity)
    implements Serializable {
  public enum Severity {
    ERROR,
    WARNING
  }

  /// Creates a strict diagnostic. Only an explicit compiler policy can downgrade an editorial rule.
  public static Diagnostic error(
      String rule,
      String message,
      String fix,
      Location location,
      @Nullable Location firstOccurrence) {
    return new Diagnostic(rule, message, fix, location, firstOccurrence, Severity.ERROR);
  }

  /// Formats the rule, contextual locations, message and suggested correction.
  public String format() {
    var where = location.describe();
    var first = firstOccurrence == null ? "" : firstOccurrence.describe();
    return "["
        + rule
        + (severity == Severity.WARNING ? "] warning: " : "] ")
        + (where.isEmpty() ? "" : where + ": ")
        + message
        + (first.isEmpty() || first.equals(where) ? "" : "\n  First occurrence: " + first)
        + "\n  Fix: "
        + fix;
  }
}
