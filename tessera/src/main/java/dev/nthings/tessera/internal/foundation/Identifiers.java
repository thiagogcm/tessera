package dev.nthings.tessera.internal.foundation;

import java.util.Locale;

/// Compiler-facing: the spelling rules for generated identifiers, such as DOM ids, class names,
/// transition names and file names, and for the attribute and CSS keywords enum constants name.
public final class Identifiers {

  private Identifiers() {}

  /// Replaces each character outside `[A-Za-z0-9_-]` with `-`. Throws IllegalArgumentException if
  /// `raw` is empty.
  public static String sanitize(String raw) {
    if (raw.isEmpty()) {
      throw new IllegalArgumentException("Identifier cannot be empty");
    }
    var sb = new StringBuilder(raw.length());
    for (int i = 0, len = raw.length(); i < len; i++) {
      sb.append(sanitize(raw.charAt(i)));
    }
    return sb.toString();
  }

  private static char sanitize(char c) {
    var allowed =
        (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '_';
    return allowed ? c : '-';
  }

  /// Compiler-facing: sanitizes `raw` as [#sanitize(String)] does, then collapses runs of `-` to
  /// one, so the result never contains `--`, the separator of id-scoped DOM ids. Throws
  /// IllegalArgumentException if `raw` is empty.
  public static String sanitizeLocalId(String raw) {
    if (raw.isEmpty()) {
      throw new IllegalArgumentException("Identifier cannot be empty");
    }
    var sb = new StringBuilder(raw.length());
    var previous = '\0';
    for (int i = 0, len = raw.length(); i < len; i++) {
      var c = sanitize(raw.charAt(i));
      if (c != '-' || previous != '-') {
        sb.append(c);
      }
      previous = c;
    }
    return sb.toString();
  }

  /// Converts a camel-case or Pascal-case name to kebab-case, so `MetricCard` gives `metric-card`.
  /// Other characters become `-`, and an empty name gives `scope`.
  public static String fromClassName(String className) {
    if (className.isEmpty()) {
      return "scope";
    }
    var sb = new StringBuilder(className.length() + 4);
    for (int i = 0, len = className.length(); i < len; i++) {
      var c = className.charAt(i);
      if (c >= 'A' && c <= 'Z') {
        if (i > 0) {
          sb.append('-');
        }
        sb.append((char) (c + ('a' - 'A')));
      } else if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '-') {
        sb.append(c);
      } else {
        sb.append('-');
      }
    }
    return sb.toString();
  }

  /// Converts an enum constant name to kebab-case, so `SHOW_MODAL` gives `show-modal`.
  public static String fromConstant(String constantName) {
    return constantName.toLowerCase(Locale.ROOT).replace('_', '-');
  }
}
