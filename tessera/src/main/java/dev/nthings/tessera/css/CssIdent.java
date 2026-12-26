package dev.nthings.tessera.css;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/// Validates the CSS identifiers that name [Container], [Keyframes], [Group], [Anchor], [Counter],
/// [CustomProperty] and [DesignToken] handles.
final class CssIdent {

  private static final Pattern PLAIN = Pattern.compile("-?[A-Za-z_][A-Za-z0-9_-]*");
  private static final Pattern CUSTOM = Pattern.compile("[A-Za-z0-9_][A-Za-z0-9_-]*");

  /// Rejected as names: the CSS-wide keywords, `default`, and `none`, which name-taking properties
  /// also accept as values.
  private static final Set<String> RESERVED =
      Set.of("initial", "inherit", "unset", "revert", "revert-layer", "default", "none");

  private CssIdent() {}

  /// Requires `name` to be a plain name, such as `metric-card`. Throws IllegalArgumentException for
  /// a dashed name, for `none`, `default`, or a CSS-wide keyword in any letter case, and for text
  /// that is not an identifier.
  static void requirePlain(String name) {
    require(PLAIN, name);
    if (RESERVED.contains(name.toLowerCase(Locale.ROOT))) {
      throw new IllegalArgumentException("'" + name + "' is a CSS keyword, not a name");
    }
  }

  /// Requires `name` to form the dashed identifier `--name`. Throws IllegalArgumentException if it
  /// is empty, starts with `-`, or has characters outside `[A-Za-z0-9_-]`.
  static void requireCustom(String name) {
    require(CUSTOM, name);
  }

  /// Grid line names also exclude the placement keywords auto and span.
  static void requireGridName(String name) {
    requirePlain(name);
    if (name.equalsIgnoreCase("auto") || name.equalsIgnoreCase("span")) {
      throw new IllegalArgumentException("Reserved grid name: " + name);
    }
  }

  static void requireFontTag(String tag) {
    if (tag.length() != 4 || tag.chars().anyMatch(c -> c < 32 || c > 126)) {
      throw new IllegalArgumentException(
          "A font tag is four printable ASCII characters: '" + tag + "'");
    }
  }

  private static void require(Pattern pattern, String name) {
    if (name.startsWith("--")) {
      throw new IllegalArgumentException("Pass the name without a leading '--': '" + name + "'");
    }
    if (!pattern.matcher(name).matches()) {
      throw new IllegalArgumentException("Not a CSS identifier: '" + name + "'");
    }
  }
}
