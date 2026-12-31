package dev.nthings.tessera.css;

import dev.nthings.tessera.internal.foundation.Decimals;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.StringJoiner;
import org.owasp.encoder.Encode;

/// The CSS text of a value whose category is all the library needs to know about it. The factory
/// that builds one, on the category's interface, has already validated and formatted it.
record CssText(String toCss)
    implements CssLength,
        CssNumber,
        CssDuration,
        Easing,
        Border,
        CssFilter,
        CssImage,
        CssShape,
        CssContent,
        CssShadow,
        FontStack,
        GridPlacement,
        GridTrack,
        Transform {

  /// `value` followed by `unit`, such as `12px`.
  static CssText of(double value, String unit) {
    return new CssText(Decimals.format(value) + unit);
  }

  /// A finite, nonnegative `value` followed by `unit`. Throws IllegalArgumentException for any
  /// other, naming it `what`.
  static CssText nonNegative(String what, double value, String unit) {
    if (!Double.isFinite(value) || value < 0) {
      throw new IllegalArgumentException(what + " must be finite and nonnegative: " + value);
    }
    return of(value, unit);
  }

  /// `text` as a quoted, escaped CSS string.
  static CssText quoted(String text) {
    return new CssText("\"" + Encode.forCssString(text) + "\"");
  }

  /// `name(first, second, ...)`.
  static CssText function(String name, CssValue... arguments) {
    return function(name, List.of(arguments));
  }

  static CssText function(String name, List<? extends CssValue> arguments) {
    return new CssText(name + "(" + joined(", ", arguments) + ")");
  }

  /// `first second ...`.
  static CssText spaced(CssValue... parts) {
    return new CssText(joined(" ", List.of(parts)));
  }

  /// The text of `values` in order, with `separator` between them.
  static String joined(String separator, Collection<? extends CssValue> values) {
    var text = new StringJoiner(separator);
    values.forEach(value -> text.add(value.toCss()));
    return text.toString();
  }

  /// The arguments of a factory that takes one or more values.
  static <T> List<T> listOf(T first, T[] rest) {
    var values = new ArrayList<T>(rest.length + 1);
    values.add(first);
    values.addAll(List.of(rest));
    return List.copyOf(values);
  }
}
