package dev.nthings.tessera.visualization;

import dev.nthings.tessera.css.CssColor;
import java.util.function.DoubleFunction;
import java.util.function.ToDoubleFunction;

/// One measured quantity on a [SeriesChart]. Reuse this projection for custom layers such as
/// `plot.band(low, high)`. Include the unit in the formatter or in the label.
public record SeriesMetric<T>(
    String label, CssColor color, ToDoubleFunction<T> value, DoubleFunction<String> format)
    implements ToDoubleFunction<T> {
  public SeriesMetric {
    if (label.isBlank()) {
      throw new IllegalArgumentException("Give the measurement a visible legend label");
    }
  }

  @Override
  public double applyAsDouble(T observation) {
    return value.applyAsDouble(observation);
  }

  public String reading(T observation) {
    return format.apply(applyAsDouble(observation));
  }
}
