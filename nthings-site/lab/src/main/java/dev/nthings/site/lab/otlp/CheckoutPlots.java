package dev.nthings.site.lab.otlp;

import static dev.nthings.tessera.css.CssLength.*;

import dev.nthings.site.design.Look;
import dev.nthings.tessera.components.Icon;
import dev.nthings.tessera.css.*;
import dev.nthings.tessera.visualization.*;
import dev.nthings.tessera.visualization.TimeSeries.Aligned;
import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/// Reuse the projected paths and the pooled distribution while the cursor moves.
final class CheckoutPlots {
  static final int WIDTH = 960;
  // Plot colors also carry small text in the legend, on both paper and navy.
  private static final CssColor BLUE =
      Look.TRACE.mix(CssColor.Space.OKLAB, 74, Tokens.TEXT_PRIMARY);
  private static final CssColor LIME =
      Look.SIGNAL_LINE.mix(CssColor.Space.OKLAB, 74, Tokens.TEXT_PRIMARY);
  static final SeriesMetric<CheckoutHistory> PEAK =
      new SeriesMetric<>(CheckoutHistory::peakMillis, CheckoutPlots::millis);
  static final SeriesMetric<CheckoutHistory> MEAN =
      new SeriesMetric<>(CheckoutHistory::meanMillis, CheckoutPlots::millis);
  static final SeriesMetric<CheckoutHistory> RATE =
      new SeriesMetric<>(CheckoutHistory::requests, n -> (int) n + " / s");

  final TimeSeries<CheckoutHistory> source;
  final CheckoutHistory.Filter filter;
  final TimeSeries<CheckoutHistory> data;
  final TimeSeries<Aligned<CheckoutHistory>> readings;
  final Optional<SeriesReference<CheckoutHistory>> previous;
  final SeriesChart<CheckoutHistory> latency;
  final SeriesChart<CheckoutHistory> traffic;
  final Optional<Sample<CheckoutHistory>> peak;
  final String totals;
  final String comparison;

  CheckoutPlots(SeriesView<CheckoutHistory> view, CheckoutHistory.Filter filter) {
    this.filter = filter;
    source = view.visible().series();
    data = filter.apply(source);
    var before = view.overview().previous(data.window());
    previous = before.map(p -> new SeriesReference<>(filter.apply(p.source()), data.window()));
    readings = data.align(previous);
    peak = data.samples().stream().max(Comparator.comparingDouble(s -> s.value().peakMillis()));
    totals = summary(data, source);
    comparison =
        previous
            .map(prior -> {
              var source = prior.source();
              return "Previous · "
                  + clock(source.window().start())
                  + " – "
                  + clock(source.window().end())
                  + " UTC · "
                  + summary(source, before.orElseThrow().source());
            })
            .orElse("Select a shorter or later range to compare with the preceding period.");
    var ticks = data.window().ticks(5, CheckoutPlots::clock);
    var reports =
        filter.equals(CheckoutHistory.Filter.ALL)
            ? view.visible()
            : data.regular(view.visible().step());
    var duration = latency(reports, 112);
    latency =
        duration
            .chart(
                "Checkout latency",
                Look.GRID,
                ticks,
                duration.scale().ticks(3, n -> (int) (n / 1000) + " s"))
            .layer(
                duration
                    .level(Settings.SLOW.toMillis())
                    .stroke(Look.PACKAGE_EDGE)
                    .strokeDashes(5, 4))
            .layer(duration.band(MEAN, PEAK).fill(Look.SIGNAL_LINE).opacity(.22))
            .line(MEAN.trace("Mean", BLUE))
            .line(PEAK.trace("Peak", LIME), path -> path.strokeWidth(px(3)));
    int max = Math.max(busiest(data), previous.map(p -> busiest(p.source())).orElse(0));
    int ceiling = Math.max(2, (max + 1) / 2 * 2);
    var volume = new SeriesPlot<>(reports, new LinearScale(0, ceiling), WIDTH, 66);
    traffic =
        volume
            .chart(
                "Checkouts per second",
                Look.GRID,
                ticks,
                volume.scale().ticks(2, n -> Integer.toString((int) n)))
            .step(RATE.trace("Traffic", Look.PAD), path -> path.strokeWidth(px(3)));
    previous.ifPresent(prior -> {
      latency.line(PEAK.trace("Previous peak", Look.PAD).against(prior));
      traffic.step(RATE.trace("Previous", BLUE).against(prior));
    });
    for (var sample : data.samples()) {
      if (sample.value().errors() > 0) {
        double x = volume.x(sample.time());
        traffic.layer(
            Icon.line(x, volume.height() - 8, x, volume.height())
                .nonScalingStroke()
                .stroke(Tokens.STATUS_DANGER)
                .strokeWidth(px(4)));
      }
    }
  }

  static SeriesChart<CheckoutHistory> overview(RegularSeries<CheckoutHistory> data) {
    var plot = latency(data, 48);
    return plot.chart(
            "Checkout range", Look.GRID, data.window().ticks(4, CheckoutPlots::clock), List.of())
        .layer(plot.area(PEAK, 0).fill(Look.SIGNAL_LINE).opacity(.24))
        .line(PEAK.trace("Peak", LIME), path -> path.strokeWidth(px(3)));
  }

  private static SeriesPlot<CheckoutHistory> latency(
      RegularSeries<CheckoutHistory> data, int height) {
    return new SeriesPlot<>(data, new LinearScale(0, 3000), WIDTH, height);
  }

  private static int busiest(TimeSeries<CheckoutHistory> data) {
    return data.samples().stream().mapToInt(s -> s.value().requests()).max().orElse(0);
  }

  private String summary(TimeSeries<CheckoutHistory> data, TimeSeries<CheckoutHistory> population) {
    int all = population.samples().stream().mapToInt(s -> s.value().requests()).sum();
    if (all == 0) return "No checkouts";
    if (data.samples().isEmpty()) return "0 of " + all + " checkouts · no matches";
    var latency =
        Distribution.combine(data.samples().stream().map(s -> s.value().latency()).toList());
    var errors = data.samples().stream().mapToInt(s -> s.value().errors()).sum();
    long slow = latency.histogram(Bands.splitAt(Settings.SLOW.toMillis())).getLast().count();
    return latency.size()
        + (filter.equals(CheckoutHistory.Filter.ALL) ? "" : " of " + all)
        + (all == 1 ? " checkout" : " checkouts")
        + " · "
        + errors
        + (errors == 1 ? " error" : " errors")
        + " · p50 "
        + latency.percentile(50).orElseThrow()
        + " ms · p95 "
        + latency.percentile(95).orElseThrow()
        + " ms · "
        + slow
        + " at least 1 s";
  }

  Optional<Long> position(Sample<CheckoutHistory.Order> pin) {
    if (contains(data, pin)) return Optional.of(pin.time());
    return previous
        .filter(period -> contains(period.source(), pin))
        .map(period -> period.window().start() + (pin.time() - period.source().window().start()));
  }

  private static boolean contains(
      TimeSeries<CheckoutHistory> series, Sample<CheckoutHistory.Order> pin) {
    return series
        .at(pin.time())
        .filter(report -> report.value().orders().contains(pin.value()))
        .isPresent();
  }

  String describe(Sample<Aligned<CheckoutHistory>> sample) {
    return sample
            .value()
            .current()
            .map(CheckoutPlots::reading)
            .orElseGet(() -> clock(sample.time()) + " · no matching checkout")
        + previous.map(p -> " · Previous " + prior(p, sample.time())).orElse("");
  }

  static String prior(SeriesReference<CheckoutHistory> prior, long time) {
    return prior
        .at(time)
        .map(CheckoutPlots::reading)
        .orElseGet(() -> clock(prior.sourceTime(time)) + " · no matching checkout");
  }

  private static String reading(Sample<CheckoutHistory> sample) {
    var second = sample.value();
    return clock(sample.time())
        + " · "
        + RATE.reading(second)
        + " · "
        + second.errors()
        + (second.errors() == 1 ? " error" : " errors")
        + " · mean "
        + MEAN.reading(second)
        + " · peak "
        + PEAK.reading(second);
  }

  private static String millis(double n) {
    return Math.round(n) + " ms";
  }

  static String clock(long time) {
    return two(time / 3600 % 24) + ":" + two(time / 60 % 60) + ":" + two(time % 60);
  }

  private static String two(long number) {
    return number < 10 ? "0" + number : Long.toString(number);
  }
}
