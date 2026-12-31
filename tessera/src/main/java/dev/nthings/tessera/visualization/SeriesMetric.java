package dev.nthings.tessera.visualization;

import dev.nthings.tessera.css.CssColor;
import java.util.Optional;
import java.util.function.DoubleFunction;
import java.util.function.ToDoubleFunction;

/// A measurement and its unit-aware formatter. Use it directly in projected paths or give each
/// appearance a label and color with [#trace].
public record SeriesMetric<T>(ToDoubleFunction<T> value, DoubleFunction<String> format)
    implements ToDoubleFunction<T> {
  @Override
  public double applyAsDouble(T observation) {
    return value.applyAsDouble(observation);
  }

  public String reading(T observation) {
    return format.apply(applyAsDouble(observation));
  }

  /// A trace of this measurement for [SeriesChart#line] or [SeriesChart#step], named `label` in the
  /// legend and readings.
  public Trace<T> trace(String label, CssColor color) {
    return new Trace<>(this, label, color, Optional.empty());
  }

  /// One appearance of a measurement. Both line and step traces accept a reference period.
  public record Trace<T>(
      SeriesMetric<T> metric,
      String label,
      CssColor color,
      Optional<SeriesReference<T>> reference) {
    public Trace {
      if (label.isBlank()) {
        throw new IllegalArgumentException("Give the trace a visible label");
      }
    }

    public Trace<T> against(SeriesReference<T> period) {
      return new Trace<>(metric, label, color, Optional.of(period));
    }
  }
}
