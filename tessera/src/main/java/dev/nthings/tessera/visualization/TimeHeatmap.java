package dev.nthings.tessera.visualization;

import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.SvgPath;
import dev.nthings.tessera.core.SvgTag;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.visualization.Distribution.Bucket;
import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.function.LongFunction;

/// One column per integer tick, with higher values at the top. Each column extends half a tick
/// either side of its timestamp and clips at the axis endpoints. Axes and guides therefore align
/// with a [SeriesPlot] on the same window. Missing reports leave gaps. A reported empty population
/// has a full column of zeros. Prepare once per displayed snapshot.
public final class TimeHeatmap implements SamplePlot<List<Bucket>> {
  private final int width;
  private final int height;
  private final TimeSeries<List<Bucket>> columns;
  private final Distribution total;
  private final List<Bucket> histogram;
  private final BandScale<Bucket> rows;

  /// Split at the same measurement boundaries for each report and for the whole interval.
  public TimeHeatmap(TimeSeries<Distribution> series, int width, int height, long... splits) {
    if (width < 1 || height < 1) {
      throw new IllegalArgumentException("Expected positive plot dimensions");
    }
    this.width = width;
    this.height = height;
    total = Distribution.combine(series.samples().stream().map(Sample::value).toList());
    histogram = total.histogram(splits);
    columns = series.map(data -> data.histogram(splits));
    rows = new BandScale<>(histogram);
  }

  @Override
  public int width() {
    return width;
  }

  @Override
  public int height() {
    return height;
  }

  /// Pool just the reported observations from this window, with their original frequencies.
  public Distribution total() {
    return total;
  }

  /// Counts across the displayed window, ordered from the lowest to highest band.
  public List<Bucket> histogram() {
    return histogram;
  }

  /// Per-tick histograms for a readout or equivalent table. Use [TimeSeries#at] for exact lookup.
  @Override
  public TimeSeries<List<Bucket>> series() {
    return columns;
  }

  /// Vertical ticks at the center of each band. Pass them to [#frame].
  public List<Tick<Bucket>> ticks() {
    return rows.ticks(Bucket::label);
  }

  /// Pick the column covering this position. At a divider the later tick wins.
  @Override
  public Optional<Sample<List<Bucket>>> pick(double x) {
    return x >= 0 && x <= width ? columns.at(timeAt(x)) : Optional.empty();
  }

  /// Pick one bucket in local SVG coordinates. Never snap across gaps.
  public Optional<Sample<Bucket>> pick(double x, double y) {
    if (!(y >= 0 && y <= height)) {
      return Optional.empty();
    }
    int index = Math.min(histogram.size() - 1, (int) ((height - y) / height * histogram.size()));
    return pick(x).map(s -> new Sample<>(s.time(), s.value().get(index)));
  }

  /// Paint one path per color. Use a small palette and supply a distinct color for zero. Add the
  /// group to a [PlotFrame] surface, then add guides or other overlays in paint order.
  public TagElement cells(LongFunction<CssColor> color) {
    var paths = new LinkedHashMap<CssColor, SvgPath>();
    double half = .5 * width / window().duration();
    for (var column : columns.samples()) {
      double center = x(column.time());
      double left = Math.max(0, center - half);
      double right = Math.min(width, center + half);
      var buckets = column.value();
      for (int i = 0; i < buckets.size(); i++) {
        double top = (buckets.size() - i - 1) * (double) height / buckets.size();
        double bottom = (buckets.size() - i) * (double) height / buckets.size();
        var fill = color.apply(buckets.get(i).count());
        var path = paths.get(fill);
        if (path == null) {
          path = SvgPath.from(left, top);
          paths.put(fill, path);
        } else {
          path.moveTo(left, top);
        }
        path.lineTo(right, top).lineTo(right, bottom).lineTo(left, bottom).close();
      }
    }
    var group = Elements.el(SvgTag.G);
    paths.forEach((fill, path) -> group.child(path.path().fill(fill).nonScalingStroke()));
    return group;
  }
}
