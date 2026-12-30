package dev.nthings.tessera.browser.example;

import static dev.nthings.tessera.browser.example.ServiceFeed.clock;
import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssColor.srgb;
import static dev.nthings.tessera.css.CssLength.*;

import dev.nthings.tessera.browser.example.ServiceFeed.Report;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.SvgTag;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Animation;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssDuration;
import dev.nthings.tessera.css.Cursor;
import dev.nthings.tessera.css.Easing;
import dev.nthings.tessera.css.FontStack;
import dev.nthings.tessera.css.GridTrack;
import dev.nthings.tessera.css.Keyframes;
import dev.nthings.tessera.css.Overflow;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.TextAlign;
import dev.nthings.tessera.css.TrackList;
import dev.nthings.tessera.visualization.LinearScale;
import dev.nthings.tessera.visualization.PlotFrame;
import dev.nthings.tessera.visualization.RegularSeries;
import dev.nthings.tessera.visualization.SeriesChart;
import dev.nthings.tessera.visualization.SeriesMetric;
import dev.nthings.tessera.visualization.SeriesPlot;
import dev.nthings.tessera.visualization.SeriesReference;
import dev.nthings.tessera.visualization.TimePlot;
import dev.nthings.tessera.visualization.TimeSeries;
import dev.nthings.tessera.visualization.TimeSeries.Aligned;
import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/// Shared axes and marks for both the static report and live dashboard.
final class ServiceChart {
  static final CssColor BASE = srgb(0x09151d);
  static final CssColor PANEL = srgb(0x112430);
  static final CssColor GRID = srgb(0x2a424e);
  static final CssColor INK = srgb(0xf0f7f9);
  static final CssColor DIM = srgb(0xa7bfca);
  static final CssColor MINT = srgb(0x61e8c7);
  static final CssColor BLUE = srgb(0x7eb5ff);
  static final CssColor GOLD = srgb(0xffc879);
  static final CssColor VIOLET = srgb(0xd0b2ff);
  static final CssColor RED = srgb(0xff9691);
  static final int WIDTH = 960;
  private static final Animation ENTER =
      Animation.of(
          Keyframes.named("monitor-line")
              .start(s -> s.strokeDashOffset(1))
              .end(s -> s.strokeDashOffset(0)),
          CssDuration.ms(540),
          Easing.linear());
  private static final SeriesMetric<Report> MEDIAN =
      new SeriesMetric<>(Report::median, n -> (int) n + " ms");
  private static final SeriesMetric<Report> P95 =
      new SeriesMetric<>(Report::p95, n -> (int) n + " ms");
  private static final SeriesMetric<Report> RATE =
      new SeriesMetric<>(Report::requests, n -> (int) n + " req/s");

  private final TimeSeries<Report> series;
  final TimeSeries<Aligned<Report>> readings;
  private final Optional<SeriesReference<Report>> previous;
  final ServiceTimeline timeline;
  final TagElement comparison;
  final SeriesChart<Report> latency;
  final SeriesChart<Report> traffic;
  final ServiceDistribution distribution;

  final Optional<Sample<Report>> peak;
  final TagElement totals;

  ServiceChart(RegularSeries<Report> reports, Optional<SeriesReference<Report>> previous) {
    series = reports.series();
    this.previous = previous;
    readings = series.align(previous);
    timeline = new ServiceTimeline(series.window());
    var times = series.window().ticks(6, ServiceFeed::clock);
    var populated = reports.filter(Report::hasMatches);
    var duration = new SeriesPlot<>(populated, new LinearScale(0, 800), WIDTH, 192);
    // Preserve a stable scale during live traffic, but make rare errors legible when filtering.
    long busiest =
        Math.max(busiest(series), previous.map(prior -> busiest(prior.source())).orElse(0L));
    int ceiling = 240;
    for (int step : new int[] {4, 10, 20, 40, 80, 120}) {
      if (busiest <= step) {
        ceiling = step;
        break;
      }
    }
    var volume = new SeriesPlot<>(reports, new LinearScale(0, ceiling), WIDTH, 94);
    var band = gradient(MINT);
    latency =
        duration
            .chart("Response time", GRID, times, duration.scale().ticks(4, n -> "" + (int) n))
            .layer(timeline.marks(duration))
            .layer(band)
            .layer(duration.band(MEDIAN, P95).fill(band.ref()))
            .line(MEDIAN.as("p50", BLUE), path -> path.strokeDashes(px(5), px(3)))
            .line(P95.as("p95", MINT), path -> animate(path, 2.7));
    // A filtered interval can contain just one matching second between two zeroes. Give each
    // isolated point a round cap wide enough to remain visible behind the vertical pin.
    var isolated =
        populated.series().samples().stream()
            .filter(s ->
                populated.series().at(s.time() - reports.step()).isEmpty()
                    && populated.series().at(s.time() + reports.step()).isEmpty())
            .toList();
    if (!isolated.isEmpty()) {
      var points =
          new SeriesPlot<>(
              new TimeSeries<>(series.window(), isolated).regular(reports.step()),
              duration.scale(),
              WIDTH,
              duration.height());
      latency
          .layer(points.line(MEDIAN).stroke(BLUE).strokeWidth(px(10)))
          .layer(points.line(P95).stroke(MINT).strokeWidth(px(6)));
    }
    var area = gradient(GOLD);
    traffic =
        volume
            .chart("Requests per second", GRID, times, volume.scale().ticks(2, n -> "" + (int) n))
            .layer(timeline.marks(volume))
            .layer(area)
            .layer(volume.area(RATE, 0).fill(area.ref()))
            .line(RATE.as("Traffic", GOLD), path -> animate(path, 2.3));
    distribution = new ServiceDistribution(reports, timeline);
    peak =
        populated.series().samples().stream().max(Comparator.comparingLong(s -> s.value().p95()));
    var selected = ServicePeriod.of(series, distribution.heat.total());
    totals = selected.totals();
    if (previous.isPresent()) {
      var prior = previous.orElseThrow();
      latency.line(P95.as("Previous p95", VIOLET).against(prior.filter(Report::hasMatches)));
      traffic.line(RATE.as("Previous", VIOLET).against(prior));
      comparison =
          selected
              .compare(ServicePeriod.of(prior.source()))
              .child(
                  small("Dotted lines show previous p95 and traffic at the same offset.")
                      .textColor(DIM));
    } else {
      comparison =
          small(
                  "Previous period outside the retained minute. Select a shorter or later interval to compare.")
              .textColor(DIM);
    }
  }

  private static long busiest(TimeSeries<Report> data) {
    return data.samples().stream().mapToLong(s -> s.value().requests()).max().orElse(0);
  }

  static String describe(Sample<Report> s) {
    if (!s.value().hasMatches()) {
      return clock(s.time()) + ", 0 requests, no matching latency";
    }
    return clock(s.time())
        + ", p95 "
        + s.value().p95()
        + " ms, "
        + s.value().requests()
        + " requests, "
        + s.value().failed()
        + (s.value().failed() == 1 ? " error" : " errors");
  }

  // The tooltip is also the slider's accessible description. Add to the value read on focus.
  String hint(Sample<Aligned<Report>> sample) {
    var current = sample.value().current();
    if (current.isEmpty()) {
      return reading(sample);
    }
    var report = current.orElseThrow().value();
    var time = clock(sample.time());
    if (!report.hasMatches()) {
      return time + " · Clear filters to see all checkouts";
    }
    return time
        + " · Median "
        + report.median()
        + " ms · Slowest "
        + report.longest()
        + " ms ("
        + report.slowest().service()
        + ")";
  }

  String reading(Sample<Aligned<Report>> sample) {
    var current =
        sample
            .value()
            .current()
            .map(ServiceChart::describe)
            .orElseGet(() -> clock(sample.time()) + ", no report");
    return current + context(sample.time());
  }

  String heatReading(Sample<Aligned<Report>> sample) {
    var column = distribution.heat.series().at(sample.time());
    return column.isPresent()
        ? ServiceDistribution.describe(column.orElseThrow()) + context(sample.time())
        : reading(sample);
  }

  private String context(long time) {
    String events = timeline.at(time);
    return previous.map(prior -> ", previous " + priorReading(prior, time)).orElse("")
        + (events.isEmpty() ? "" : ", " + events);
  }

  private static String priorReading(SeriesReference<Report> prior, long time) {
    var report = prior.at(time);
    return report.isPresent()
        ? describe(report.orElseThrow())
        : clock(prior.sourceTime(time)) + ", no report";
  }

  static SeriesChart<Report> overview(RegularSeries<Report> data) {
    var plot = new SeriesPlot<>(data, new LinearScale(0, 800), WIDTH, 58);
    return plot.chart(
            "Latency overview", GRID, data.window().ticks(2, ServiceFeed::clock), List.of())
        .layer(new ServiceTimeline(data.window()).marks(plot))
        .layer(plot.area(P95, 0).fill(MINT).opacity(.12))
        .line(P95.as("p95", MINT));
  }

  TimeSeries<Report> series() {
    return series;
  }

  static TagElement row() {
    return div().flex().itemsCenter().justifyBetween().flexWrap().gap(px(10));
  }

  static TagElement label(String title) {
    return small(title)
        .fontFamily(FontStack.Generic.MONOSPACE)
        .fontSize(px(12))
        .letterSpacing(px(1))
        .textColor(DIM);
  }

  private static TagElement gradient(CssColor color) {
    return el(SvgTag.LINEAR_GRADIENT)
        .attr("x2", "0%")
        .attr("y2", "100%")
        .children(
            el(SvgTag.STOP).attr("offset", "0").stopColor(color).attr("stop-opacity", ".5"),
            el(SvgTag.STOP).attr("offset", "1").stopColor(color).attr("stop-opacity", ".035"));
  }

  private static void animate(TagElement path, double width) {
    path.strokeWidth(px(width)).attr("pathLength", "1").strokeDashes(1, 1).animation(ENTER);
  }

  static TagElement card(
      SeriesChart<Report> chart,
      Optional<? extends Sample<?>> active,
      Optional<Sample<Report>> pinned,
      Function<TagElement, IntoElement> bind) {
    var header = row().child(strong(chart.title())).child(chart.legend(active).fontSize(px(14)));
    var body = chart.layout(active, svg -> bind.apply(guides(svg, chart.plot(), active, pinned)));
    return decorate(PlotFrame.panel(header, body.fontSize(px(11)).textColor(DIM).mt(px(18))));
  }

  static TagElement guides(
      TagElement svg,
      TimePlot plot,
      Optional<? extends Sample<?>> active,
      Optional<Sample<Report>> pinned) {
    svg.on(State.FOCUS_VISIBLE, s -> s.outline(Border.solid(px(2), INK)));
    pinned
        .filter(p -> plot.window().contains(p.time()))
        .ifPresent(p ->
            svg.child(plot.rule(p.time()).attr("class", "pin").stroke(RED).strokeWidth(px(2))));
    active.ifPresent(
        p -> svg.child(plot.rule(p.time()).stroke(INK).strokeWidth(px(1.5)).strokeDashes(4, 3)));
    return svg;
  }

  static TagElement box(TagElement heading) {
    return decorate(div(heading));
  }

  private static TagElement decorate(TagElement content) {
    return content
        .p(px(16))
        .bg(PANEL)
        .border(Border.hairline(GRID))
        .rounded(px(13))
        .minInlineSize(zero());
  }

  TagElement observations() {
    return details(
            summary("View samples · " + series.samples().size() + " seconds reported")
                .cursor(Cursor.POINTER)
                .py(px(10))
                .textColor(DIM))
        .minInlineSize(zero());
  }

  TagElement samples(
      Optional<ElementRef> keys, Function<Sample<Aligned<Report>>, IntoElement> time) {
    var headers = tr();
    for (String column : List.of("Time", "Requests", "p50", "p95", "Errors", "Slowest")) {
      headers.child(th(column).px(px(6)));
    }
    for (var bucket : distribution.heat.histogram()) {
      headers.child(th(ServiceDistribution.label(bucket.band())).px(px(6)));
    }
    previous.ifPresent(_ -> headers.child(th("Previous period").inlineSize(px(230))));
    headers.child(th("Timeline annotations").inlineSize(px(240)));
    var body = tbody();
    for (var sample : readings.samples().reversed()) {
      var current = sample.value().current();
      var row = tr(th(time.apply(sample)).attr("scope", "row"));
      if (current.isEmpty()) {
        row.child(
            td("No report · inspect previous period")
                .attr("colspan", Integer.toString(5 + distribution.heat.histogram().size())));
      } else {
        var data = current.orElseThrow().value();
        row.children(
            td("" + data.requests()),
            td(data.hasMatches() ? "" + data.median() : "—"),
            td(data.hasMatches() ? "" + data.p95() : "—"),
            td("" + data.failed()),
            td(data.hasMatches() ? "" + data.longest() : "—"));
        for (var bucket : distribution.heat.series().at(sample.time()).orElseThrow().value()) {
          row.child(td(Long.toString(bucket.count())));
        }
      }
      previous.ifPresent(prior -> row.child(td(priorReading(prior, sample.time()))));
      row.child(td(timeline.at(sample.time())).ps(px(12)));
      body.child(row.key(Long.toString(sample.time())));
    }
    var grid =
        div(table(
                    caption("Observed seconds, newest first").textAlign(TextAlign.START),
                    thead(headers),
                    body)
                .inlineSize(pct(100))
                .minInlineSize(px(previous.isPresent() ? 1460 : 1190))
                .textAlign(TextAlign.END)
                .fontSize(px(14)))
            .overflowX(Overflow.AUTO)
            .tabIndex(0)
            .role(Role.REGION)
            .ariaLabel("Sample history")
            .maxBlockSize(px(248));
    keys.ifPresent(grid::ariaDescribedBy);
    return div(
            small(
                    "Durations are in milliseconds. A dash means no matching requests. Scroll across for earlier readings and event sources. Band counts use the selected period. Annotations describe the whole service.")
                .textColor(DIM),
            grid)
        .grid()
        .gap(px(8))
        .gridColumns(TrackList.of(GridTrack.flexible()));
  }
}
