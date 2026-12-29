package dev.nthings.tessera.visualization;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.ToDoubleFunction;

/// One axis label. Position is normalized, so the same ticks work in CSS and SVG.
public record Tick<T>(T value, double position, String label) {
  public Tick {
    if (!(position >= 0 && position <= 1)) {
      throw new IllegalArgumentException("Expected a tick position between 0 and 1");
    }
  }

  static <T> List<Tick<T>> divide(
      int divisions,
      IntFunction<T> sample,
      ToDoubleFunction<T> position,
      Function<T, String> label) {
    if (divisions < 1 || divisions > 1000) {
      throw new IllegalArgumentException("Choose between 1 and 1000 axis divisions");
    }
    var ticks = new ArrayList<Tick<T>>(divisions + 1);
    for (int i = 0; i <= divisions; i++) {
      T value = sample.apply(i);
      double x = position.applyAsDouble(value);
      if (ticks.isEmpty() || x > ticks.getLast().position()) {
        ticks.add(new Tick<>(value, x, label.apply(value)));
      }
    }
    return List.copyOf(ticks);
  }
}
