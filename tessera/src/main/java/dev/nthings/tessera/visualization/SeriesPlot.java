package dev.nthings.tessera.visualization;

import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.SvgPath;
import dev.nthings.tessera.core.SvgTag;
import dev.nthings.tessera.core.TagElement;
import java.util.Optional;
import java.util.function.ToDoubleFunction;
import org.jspecify.annotations.Nullable;

/// A time axis and a clamped value axis in local SVG units. Each layer is a single path with
/// separate subpaths for consecutive runs. Missing ticks never become sloping lines or zeros.
public record SeriesPlot<T>(TimeSeries<T> series, LinearScale scale, int width, int height) {
  public SeriesPlot {
    if (width < 1 || height < 1) {
      throw new IllegalArgumentException("Expected positive plot dimensions");
    }
  }

  public TagElement svg(String label) {
    return Elements.el(SvgTag.SVG)
        .ariaLabel(label)
        .attr("viewBox", "0 0 " + width + " " + height)
        .attr("preserveAspectRatio", "none");
  }

  public double x(long time) {
    return width * series.window().fraction(time);
  }

  public double y(double value) {
    return height * (1 - scale.fraction(value));
  }

  /// Snap to an observation, including across gaps. Reject points outside the horizontal axis.
  public Optional<TimeSeries.Sample<T>> pick(double x) {
    var samples = series.samples();
    if (!(x >= 0 && x <= width) || samples.isEmpty()) {
      return Optional.empty();
    }
    // Compare projected midpoints directly. Rounding to ticks first biases picks across gaps.
    int left = 0;
    int right = samples.size() - 1;
    while (left < right) {
      int mid = (left + right) >>> 1;
      double boundary = (x(samples.get(mid).time()) + x(samples.get(mid + 1).time())) * .5;
      if (x > boundary) {
        left = mid + 1;
      } else {
        right = mid;
      }
    }
    return Optional.of(samples.get(left));
  }

  public TagElement line(ToDoubleFunction<T> value) {
    return path(value, null, false).fillNone().nonScalingStroke().attr("stroke-linecap", "round");
  }

  /// Hold the previous observation up to the next tick.
  public TagElement step(ToDoubleFunction<T> value) {
    return path(value, null, true).fillNone().nonScalingStroke().attr("stroke-linecap", "round");
  }

  public TagElement area(ToDoubleFunction<T> value, double baseline) {
    return path(value, _ -> baseline, false);
  }

  /// Close the upper boundary along the lower boundary in reverse time order.
  public TagElement band(ToDoubleFunction<T> lower, ToDoubleFunction<T> upper) {
    return path(upper, lower, false);
  }

  private TagElement path(
      ToDoubleFunction<T> upper, @Nullable ToDoubleFunction<T> lower, boolean step) {
    var samples = series.samples();
    if (samples.isEmpty()) {
      return Elements.el(SvgTag.PATH);
    }
    var first = samples.getFirst();
    double previous = y(upper.applyAsDouble(first.value()));
    var path = SvgPath.from(x(first.time()), previous);
    int start = 0;
    for (int i = 0; i < samples.size(); i++) {
      var sample = samples.get(i);
      double x = x(sample.time());
      double y = i == 0 ? previous : y(upper.applyAsDouble(sample.value()));
      if (i > 0 && i == start) {
        path.moveTo(x, y);
      } else if (i > start) {
        if (step) {
          path.lineTo(x, previous);
        }
        path.lineTo(x, y);
      }
      previous = y;
      if (i + 1 < samples.size() && samples.get(i + 1).time() - sample.time() == 1) {
        continue;
      }
      if (lower != null) {
        for (int j = i; j >= start; j--) {
          var back = samples.get(j);
          path.lineTo(x(back.time()), y(lower.applyAsDouble(back.value())));
        }
        path.close();
      } else if (i == start) {
        // With round caps a zero-length segment makes a single observation visible.
        path.lineTo(x, y);
      }
      start = i + 1;
    }
    return path.path();
  }
}
