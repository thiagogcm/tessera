package dev.nthings.tessera.css;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.regex.Pattern;

/// A length literal in the precision actually sent to the browser. Comparisons and differences are
/// meaningful for literals using the same unit.
record LengthLiteral(CssLength length, BigDecimal value, String unit) {
  private static final Pattern LENGTH = Pattern.compile("(-?[0-9]+(?:\\.[0-9]+)?)(px|em|rem)");

  static LengthLiteral of(CssLength length) {
    var matcher = LENGTH.matcher(length.toCss());
    if (!matcher.matches()) {
      throw new IllegalArgumentException(
          "Expected a literal length such as 20rem: " + length.toCss());
    }
    return new LengthLiteral(
        length,
        new BigDecimal(Objects.requireNonNull(matcher.group(1))),
        Objects.requireNonNull(matcher.group(2)));
  }

  void requireAfter(LengthLiteral previous) {
    if (!unit.equals(previous.unit) || value.compareTo(previous.value) <= 0) {
      throw new IllegalArgumentException(
          "Widths must increase in the same unit: "
              + previous.length.toCss()
              + " then "
              + length.toCss());
    }
  }
}
