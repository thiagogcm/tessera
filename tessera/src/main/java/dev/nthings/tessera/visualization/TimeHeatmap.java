package dev.nthings.tessera.visualization;

import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.SvgPath;
import dev.nthings.tessera.core.SvgTag;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.visualization.Bands.Band;
import dev.nthings.tessera.visualization.Distribution.Bucket;
import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.function.LongFunction;

/// One column per regular report interval, with higher values at the top. Each column extends half
/// a step either side of its timestamp and clips at the axis endpoints. Axes and guides therefore
/// align with a [SeriesPlot] on the same window. Missing reports leave gaps. A reported empty
/// population has a full column of zeros. Prepare once per displayed snapshot.
public final class TimeHeatmap implements SamplePlot<List<Bucket>> {
  private final int width;
  private final long step;
  private final int height;
  private final TimeSeries<List<Bucket>> columns;
  private final Distribution total;
  private final List<Bucket> histogram;
  private final BandScale<Band> rows;

  /// Split at the same measurement boundaries for each report and for the whole interval.
  public TimeHeatmap(RegularSeries<Distribution> reports, int width, int height, Bands bands) {
    if (width < 1 || height < 1) {
      throw new IllegalArgumentException("Expected positive plot dimensions");
    }
    this.width = width;
    step = reports.step();
    var series = reports.series();
    this.height = height;
    total = Distribution.combine(series.samples().stream().map(Sample::value).toList());
    histogram = total.histogram(bands);
    columns = series.map(data -> data.histogram(bands));
    rows = new BandScale<>(bands.intervals());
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
  public List<Tick<Band>> ticks() {
    return rows.ticks(Band::label);
  }

  /// Pick the column covering this position. At a divider the later tick wins.
  @Override
  public <R> Optional<Sample<R>> pick(double x, TimeSeries<R> reports) {
    if (!(x >= 0 && x <= width)) {
      return Optional.empty();
    }
    long last = window().duration() / step;
    long index = Math.min(last, Math.round(x / width * last));
    return reports.at(window().start() + index * step);
  }

  /// Pick one bucket in local SVG coordinates. Never snap across gaps.
  public Optional<Sample<Bucket>> pick(double x, double y) {
    return rows.keyAt((height - y) / height)
        .flatMap(band -> pick(x).map(s -> new Sample<>(s.time(), s.value().get(rows.index(band)))));
  }

  /// Paint one path per color. Use a small palette and supply a distinct color for zero. Add the
  /// group to a [PlotFrame] surface, then add guides or other overlays in paint order.
  public TagElement cells(LongFunction<CssColor> color) {
    var paths = new LinkedHashMap<CssColor, SvgPath>();
    double half = .5 * width * step / window().duration();
    for (var column : columns.samples()) {
      double center = x(column.time());
      double left = Math.max(0, center - half);
      double right = Math.min(width, center + half);
      for (var bucket : column.value()) {
        double bottom = height * (1 - rows.start(bucket.band()));
        double top = bottom - height * rows.width();
        var fill = color.apply(bucket.count());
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
