package dev.nthings.site.lab.otlp;

import static dev.nthings.tessera.css.CssLength.*;

import dev.nthings.site.design.Look;
import dev.nthings.tessera.css.*;
import dev.nthings.tessera.visualization.*;
import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/// Reuse the projected paths and the pooled distribution while the cursor moves.
final class CheckoutPlots {
  static final int WIDTH = 960;
  static final SeriesMetric<CheckoutHistory> PEAK =
      new SeriesMetric<>(CheckoutHistory::peakMillis, CheckoutPlots::millis);
  static final SeriesMetric<CheckoutHistory> MEAN =
      new SeriesMetric<>(CheckoutHistory::meanMillis, CheckoutPlots::millis);
  static final SeriesMetric<CheckoutHistory> RATE =
      new SeriesMetric<>(CheckoutHistory::requests, n -> (int) n + " / s");

  final TimeSeries<CheckoutHistory> data;
  final Optional<SeriesReference<CheckoutHistory>> previous;
  final SeriesChart<CheckoutHistory> latency;
  final SeriesChart<CheckoutHistory> traffic;
  final Optional<Sample<CheckoutHistory>> peak;
  final String totals;
  final String comparison;

  CheckoutPlots(SeriesView<CheckoutHistory> view) {
    data = view.visible().series();
    previous = view.overview().previous(data.window());
    peak = data.samples().stream().max(Comparator.comparingDouble(s -> s.value().peakMillis()));
    totals = summary(data);
    comparison =
        previous
            .map(prior -> {
              var source = prior.source();
              return "Previous · "
                  + clock(source.window().start())
                  + " – "
                  + clock(source.window().end())
                  + " UTC · "
                  + summary(source);
            })
            .orElse("Select a shorter or later range to compare with the preceding period.");
    var ticks = data.window().ticks(5, CheckoutPlots::clock);
    var duration = latency(data, 112);
    latency =
        duration
            .chart(
                "Checkout latency",
                Look.GRID,
                ticks,
                duration.scale().ticks(3, n -> (int) (n / 1000) + " s"))
            .layer(duration.level(1000).stroke(Look.PACKAGE_EDGE).strokeDashes(5, 4))
            .layer(duration.band(MEAN, PEAK).fill(Look.SIGNAL_LINE).opacity(.22))
            .line(MEAN.as("Mean", Look.TRACE))
            .line(PEAK.as("Peak", Look.SIGNAL_LINE), path -> path.strokeWidth(px(3)));
    int max = Math.max(busiest(data), previous.map(p -> busiest(p.source())).orElse(0));
    int ceiling = Math.max(2, (max + 1) / 2 * 2);
    var volume = new SeriesPlot<>(data, new LinearScale(0, ceiling), WIDTH, 66);
    traffic =
        volume
            .chart(
                "Checkouts per second",
                Look.GRID,
                ticks,
                volume.scale().ticks(2, n -> Integer.toString((int) n)))
            .step(RATE.as("Traffic", Look.PAD), path -> path.strokeWidth(px(3)));
    previous.ifPresent(prior -> {
      latency.line(PEAK.as("Previous peak", Look.PAD).against(prior));
      traffic.step(RATE.as("Previous", Look.TRACE).against(prior));
    });
    for (var sample : data.samples()) {
      if (sample.value().errors() > 0) {
        traffic.layer(
            volume
                .rule(sample.time())
                .stroke(Tokens.STATUS_DANGER)
                .strokeWidth(px(4))
                .opacity(.65));
      }
    }
  }

  static SeriesChart<CheckoutHistory> overview(TimeSeries<CheckoutHistory> data) {
    var plot = latency(data, 48);
    return plot.chart(
            "Checkout range", Look.GRID, data.window().ticks(4, CheckoutPlots::clock), List.of())
        .layer(plot.area(PEAK, 0).fill(Look.SIGNAL_LINE).opacity(.24))
        .line(PEAK.as("Peak", Look.SIGNAL_LINE), path -> path.strokeWidth(px(3)));
  }

  private static SeriesPlot<CheckoutHistory> latency(TimeSeries<CheckoutHistory> data, int height) {
    return new SeriesPlot<>(data, new LinearScale(0, 3000), WIDTH, height);
  }

  private static int busiest(TimeSeries<CheckoutHistory> data) {
    return data.samples().stream().mapToInt(s -> s.value().requests()).max().orElse(0);
  }

  private static String summary(TimeSeries<CheckoutHistory> data) {
    if (data.samples().isEmpty()) return "No checkouts";
    var latency =
        Distribution.combine(data.samples().stream().map(s -> s.value().latency()).toList());
    var errors = data.samples().stream().mapToInt(s -> s.value().errors()).sum();
    long slow = latency.histogram(Bands.splitAt(1000)).getLast().count();
    return latency.size()
        + (latency.size() == 1 ? " checkout" : " checkouts")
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

  String describe(Sample<CheckoutHistory> sample) {
    return reading(sample) + previous.map(p -> " · Previous " + prior(p, sample.time())).orElse("");
  }

  static String prior(SeriesReference<CheckoutHistory> prior, long time) {
    return prior
        .at(time)
        .map(CheckoutPlots::reading)
        .orElseGet(() -> clock(prior.sourceTime(time)) + " · no checkout");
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
