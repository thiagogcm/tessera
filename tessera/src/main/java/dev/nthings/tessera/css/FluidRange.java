package dev.nthings.tessera.css;

import com.google.errorprone.annotations.CheckReturnValue;
import java.util.ArrayList;
import java.util.List;

/// Shares a series of reference widths across fluid type, spacing and dimensions. Supply one value
/// per width. The browser interpolates linearly between each pair of values and holds the endpoints
/// outside the range.
///
/// ```java
/// var range = FluidRange.container(px(320), px(480), px(960));
/// div().fontSize(range.scale(px(20), px(28), px(40)))
///     .px(range.scale(px(12), px(20), px(32)));
/// ```
///
/// Use one unit throughout, `px` or `rem`. Prefer `rem` for type that scales with the root font. An
/// `em` is rejected because it would move the reference widths with each element's font size, so
/// properties sharing a range would drift apart.
@CheckReturnValue
public final class FluidRange {
  private final CssLength source;
  private final List<LengthLiteral> widths;

  private FluidRange(CssLength source, CssLength[] stops) {
    if (stops.length < 2) {
      throw new IllegalArgumentException("A fluid range needs at least two widths");
    }
    var parsed = new ArrayList<LengthLiteral>();
    for (var stop : stops) {
      var width = literal(stop);
      if (width.value().signum() < 0) {
        throw new IllegalArgumentException("Negative reference width: " + stop.toCss());
      }
      if (!parsed.isEmpty()) {
        width.requireAfter(parsed.getLast());
      }
      parsed.add(width);
    }
    this.source = source;
    this.widths = List.copyOf(parsed);
  }

  /// Uses the nearest inline-size query container (`100cqi`). Place the container on an ancestor.
  /// Without one the browser falls back to the small viewport inline size.
  public static FluidRange container(CssLength... widths) {
    return new FluidRange(CssLength.cqi(100), widths);
  }

  /// Uses dynamic viewport width (`100dvw`), independent of ancestor containers.
  public static FluidRange viewport(CssLength... widths) {
    return new FluidRange(CssLength.dvw(100), widths);
  }

  /// One length per width, in the same unit. A series may rise, fall or stay flat. Differences use
  /// the serialized literals so CSS rounding cannot collapse a divisor.
  public CssLength scale(CssLength... values) {
    if (values.length != widths.size()) {
      throw new IllegalArgumentException(
          "Expected " + widths.size() + " values, got " + values.length);
    }
    var previous = checked(values[0]);
    var result = previous.length();
    for (int i = 1; i < values.length; i++) {
      var next = checked(values[i]);
      var change = next.value().subtract(previous.value());
      if (change.signum() != 0) {
        var start = widths.get(i - 1);
        var span = widths.get(i).value().subtract(start.value()).toPlainString();
        // Each interval contributes zero before its start and its full change after
        // its end. Keep the slope as a ratio to avoid rounding small changes away.
        var distance =
            CssLength.fluid(
                CssLength.zero(), source.minus(start.length()), new CssText(span + start.unit()));
        var step =
            distance.times(new CssText(change.abs().toPlainString())).dividedBy(new CssText(span));
        result = change.signum() > 0 ? result.plus(step) : result.minus(step);
      }
      previous = next;
    }
    return result;
  }

  private static LengthLiteral literal(CssLength length) {
    var literal = LengthLiteral.of(length);
    if (literal.unit().equals("em")) {
      throw new IllegalArgumentException(
          "A fluid range needs px or rem, which do not depend on the element's font size: "
              + length.toCss());
    }
    return literal;
  }

  private LengthLiteral checked(CssLength length) {
    var literal = literal(length);
    var unit = widths.getFirst().unit();
    if (!unit.equals(literal.unit())) {
      throw new IllegalArgumentException("Expected a " + unit + " value, got " + length.toCss());
    }
    return literal;
  }
}
