package dev.nthings.tessera.visualization;

import static dev.nthings.tessera.css.CssLength.*;

import dev.nthings.tessera.components.Icon;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.SvgPath;
import dev.nthings.tessera.core.SvgTag;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.Transform;
import dev.nthings.tessera.internal.diagnostic.SourceCapture;
import dev.nthings.tessera.internal.diagnostic.SourceProvenance;
import java.util.List;
import java.util.Optional;
import java.util.function.ToDoubleFunction;
import org.jspecify.annotations.Nullable;

/// A time axis and a clamped value axis in local SVG units. Each layer is a single path with
/// separate subpaths for consecutive runs. Adjacent samples connect only within the specified
/// maximum gap, in the same integer units as the series window.
public record SeriesPlot<T>(
    TimeSeries<T> series, LinearScale scale, int width, int height, long maxGap)
    implements SamplePlot<T> {
  /// Connect adjacent reporting buckets. A missing report breaks the path. For irregular
  /// observations supply a [TimeSeries] and an explicit maximum gap.
  public SeriesPlot(RegularSeries<T> reports, LinearScale scale, int width, int height) {
    this(reports.series(), scale, width, height, reports.step());
  }

  public SeriesPlot {
    if (width < 1 || height < 1) {
      throw new IllegalArgumentException("Expected positive plot dimensions");
    }
    if (maxGap < 1) {
      throw new IllegalArgumentException("Expected a positive maximum gap");
    }
    if (SourceProvenance.current() instanceof SourceCapture.Tracking tracking) {
      tracking.remember(this);
    }
  }

  /// Compose this snapshot with axes, grid, legend and markers. Share the horizontal ticks between
  /// plots of the same time window.
  public SeriesChart<T> chart(
      String title, CssColor grid, List<Tick<Long>> horizontal, List<Tick<Double>> vertical) {
    return new SeriesChart<>(this, frame(horizontal, vertical), title, grid);
  }

  /// A horizontal reference line at a value on the measurement scale.
  public TagElement level(double value) {
    double at = y(value);
    return Icon.line(0, at, width, at).nonScalingStroke();
  }

  /// Position an HTML overlay inside the plot area. Both coordinates scale with the surface, while
  /// the marker keeps its CSS size. Supply a sample from the displayed series.
  public TagElement marker(TimeSeries.Sample<T> sample, ToDoubleFunction<T> value) {
    double left = 100 * window().fraction(sample.time());
    double top = 100 * (1 - scale.fraction(value.applyAsDouble(sample.value())));
    return Elements.span()
        .attr("dir", "ltr")
        .absolute()
        .pointerEventsNone()
        .ariaHidden(true)
        .transform(Transform.translateX(pct(-50)).then(Transform.translateY(pct(-50))))
        .live(s -> s.insetInlineStart(pct(left)).insetBlockStart(pct(top)));
  }

  public double y(double value) {
    return height * (1 - scale.fraction(value));
  }

  /// Snap to an observation, including across gaps. Reject points outside the horizontal axis.
  @Override
  public <R> Optional<TimeSeries.Sample<R>> pick(double x, TimeSeries<R> reports) {
    var samples = reports.samples();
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
    return stroke(value, false);
  }

  /// Hold the previous observation up to the next tick.
  public TagElement step(ToDoubleFunction<T> value) {
    return stroke(value, true);
  }

  private TagElement stroke(ToDoubleFunction<T> value, boolean step) {
    return path(value, step, null).fillNone().nonScalingStroke().attr("stroke-linecap", "round");
  }

  public TagElement area(ToDoubleFunction<T> value, double baseline) {
    double base = y(baseline);
    return path(
        value,
        false,
        (path, start, end) -> {
          path.verticalTo(base);
          if (start != end) {
            path.horizontalTo(x(series.samples().get(start).time()));
          }
        });
  }

  /// Close the upper boundary along the lower boundary in reverse time order.
  public TagElement band(ToDoubleFunction<T> lower, ToDoubleFunction<T> upper) {
    return path(
        upper,
        false,
        (path, start, end) -> {
          path.verticalTo(y(lower.applyAsDouble(series.samples().get(end).value())));
          for (int i = end - 1; i >= start; i--) {
            var sample = series.samples().get(i);
            path.lineTo(x(sample.time()), y(lower.applyAsDouble(sample.value())));
          }
        });
  }

  @FunctionalInterface
  private interface Boundary {
    void trace(SvgPath path, int start, int end);
  }

  private TagElement path(ToDoubleFunction<T> upper, boolean step, @Nullable Boundary lower) {
    var samples = series.samples();
    if (samples.isEmpty()) {
      return Elements.el(SvgTag.PATH);
    }
    var first = samples.getFirst();
    double firstY = y(upper.applyAsDouble(first.value()));
    var path = SvgPath.from(x(first.time()), firstY);
    int start = 0;
    for (int i = 0; i < samples.size(); i++) {
      var sample = samples.get(i);
      double x = x(sample.time());
      double y = i == 0 ? firstY : y(upper.applyAsDouble(sample.value()));
      if (i > 0 && i == start) {
        path.moveTo(x, y);
      } else if (i > start && step) {
        path.horizontalTo(x).verticalTo(y);
      } else if (i > start) {
        path.lineTo(x, y);
      }
      if (i + 1 < samples.size() && samples.get(i + 1).time() - sample.time() <= maxGap) {
        continue;
      }
      if (lower != null) {
        lower.trace(path, start, i);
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
