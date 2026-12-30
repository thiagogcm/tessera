package dev.nthings.tessera.internal.foundation;

import java.math.BigDecimal;
import java.math.RoundingMode;

/// Compiler-facing: formats numbers for CSS values and ARIA attributes.
public final class Decimals {

  private Decimals() {}

  /// `value` in plain notation with at most three fraction digits (rounded half-even) and no
  /// trailing zeros, such as `0.5`, `12` or `-0.125`.
  public static String format(double value) {
    if (Double.compare(value, (int) value) == 0) {
      return Integer.toString((int) value);
    }
    var out = new StringBuilder(12);
    append(out, value);
    return out.toString();
  }

  /// Append SVG coordinates directly. A rounded product can hide which side of a half-way boundary
  /// the original double lay on. Use the exact converter for those cases and for magnitudes where a
  /// double cannot represent every half unit.
  public static void append(StringBuilder out, double value) {
    double scaled = Math.abs(value) * 1000;
    double rounded = Math.rint(scaled);
    if (!(scaled < 0x1.0p52) || Math.abs(scaled - rounded) >= .5) {
      out.append(exact(value));
      return;
    }
    long units = (long) rounded;
    if (value < 0 && units != 0) {
      out.append('-');
    }
    out.append(units / 1000);
    int fraction = (int) (units % 1000);
    if (fraction != 0) {
      out.append('.').append(fraction / 100);
      if (fraction % 100 != 0) {
        out.append(fraction / 10 % 10);
        if (fraction % 10 != 0) {
          out.append(fraction % 10);
        }
      }
    }
  }

  private static String exact(double value) {
    return new BigDecimal(value)
        .setScale(3, RoundingMode.HALF_EVEN)
        .stripTrailingZeros()
        .toPlainString();
  }
}
