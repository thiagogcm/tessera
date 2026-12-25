package dev.nthings.tessera.css;

import dev.nthings.tessera.internal.foundation.Decimals;
import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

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
        FontStack,
        GridPlacement,
        GridTrack,
        Transform {

  /// `value` followed by `unit`, such as `12px`.
  static CssText of(double value, String unit) {
    return new CssText(Decimals.format(value) + unit);
  }

  /// `name(first, second, ...)`.
  static CssText function(String name, CssValue... arguments) {
    return new CssText(name + "(" + joined(", ", List.of(arguments)) + ")");
  }

  /// The text of `values` in order, with `separator` between them.
  static String joined(String separator, Collection<? extends CssValue> values) {
    return values.stream().map(CssValue::toCss).collect(Collectors.joining(separator));
  }
}
