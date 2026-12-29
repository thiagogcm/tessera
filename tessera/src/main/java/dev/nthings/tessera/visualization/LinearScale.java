package dev.nthings.tessera.visualization;

import java.util.List;
import java.util.function.DoubleFunction;

/// Continuous numbers projected onto [0, 1]. For integer timestamps use [TimeWindow].
public record LinearScale(double min, double max) {
  public LinearScale {
    if (!(min < max) || !Double.isFinite(max - min)) {
      throw new IllegalArgumentException("Expected an increasing linear domain with finite span");
    }
  }

  public double fraction(double value) {
    finite(value);
    return Math.clamp((value - min) / (max - min), 0, 1);
  }

  public double valueAt(double fraction) {
    finite(fraction);
    if (fraction <= 0) {
      return min;
    }
    if (fraction >= 1) {
      return max;
    }
    return Math.clamp(min + (max - min) * fraction, min, max);
  }

  /// Includes both endpoints, omitting duplicate positions at floating-point resolution.
  public List<Tick<Double>> ticks(int divisions, DoubleFunction<String> label) {
    return Tick.divide(
        divisions, i -> valueAt((double) i / divisions), this::fraction, label::apply);
  }

  private static void finite(double value) {
    if (!Double.isFinite(value)) {
      throw new IllegalArgumentException("Expected a finite coordinate");
    }
  }
}
