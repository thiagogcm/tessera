package dev.nthings.tessera.browser.example;

import static dev.nthings.tessera.browser.example.ServiceFeed.clock;
import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssColor.srgb;
import static dev.nthings.tessera.css.CssLength.*;

import dev.nthings.tessera.browser.example.ServiceFeed.Report;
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
import dev.nthings.tessera.visualization.SeriesChart;
import dev.nthings.tessera.visualization.SeriesMetric;
import dev.nthings.tessera.visualization.SeriesPlot;
import dev.nthings.tessera.visualization.TimePlot;
import dev.nthings.tessera.visualization.TimeSeries;
import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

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
      new SeriesMetric<>("p50", BLUE, Report::median, n -> (int) n + " ms");
  private static final SeriesMetric<Report> P95 =
      new SeriesMetric<>("p95", MINT, Report::p95, n -> (int) n + " ms");
  private static final SeriesMetric<Report> RATE =
      new SeriesMetric<>("Traffic", GOLD, Report::requests, n -> (int) n + " req/s");

  private final TimeSeries<Report> series;
  private final int divisions;
  final SeriesChart<Report> latency;
  final SeriesChart<Report> traffic;
  final ServiceDistribution distribution;
  private @Nullable IntoElement rows;
  final Optional<Sample<Report>> peak;
  final TagElement totals;

  ServiceChart(TimeSeries<Report> series, int divisions) {
    this.series = series;
    this.divisions = divisions;
    var times = series.window().ticks(divisions, ServiceFeed::clock);
    var populated = series.filter(Report::hasMatches);
    var duration = new SeriesPlot<>(populated, new LinearScale(0, 800), WIDTH, 192);
    // Preserve a stable scale during live traffic, but make rare errors legible when filtering.
    long busiest = series.samples().stream().mapToLong(s -> s.value().requests()).max().orElse(0);
    int ceiling = 240;
    for (int step : new int[] {4, 10, 20, 40, 80, 120}) {
      if (busiest <= step) {
        ceiling = step;
        break;
      }
    }
    var volume = new SeriesPlot<>(series, new LinearScale(0, ceiling), WIDTH, 94);
    var band = gradient(P95.color());
    latency =
        duration
            .chart("Response time", GRID, times, duration.scale().ticks(4, n -> "" + (int) n))
            .layer(band)
            .layer(duration.band(MEDIAN, P95).fill(band.ref()))
            .line(MEDIAN, path -> path.strokeDashes(px(5), px(3)))
            .line(P95, path -> animate(path, 2.7));
    // A filtered interval can contain just one matching second between two zeroes. Give each
    // isolated point a round cap wide enough to remain visible behind the vertical pin.
    var isolated =
        populated.samples().stream()
            .filter(
                s -> populated.at(s.time() - 1).isEmpty() && populated.at(s.time() + 1).isEmpty())
            .toList();
    if (!isolated.isEmpty()) {
      var points =
          new SeriesPlot<>(
              new TimeSeries<>(series.window(), isolated),
              duration.scale(),
              WIDTH,
              duration.height());
      latency
          .layer(points.line(MEDIAN).stroke(MEDIAN.color()).strokeWidth(px(10)))
          .layer(points.line(P95).stroke(P95.color()).strokeWidth(px(6)));
    }
    var area = gradient(RATE.color());
    traffic =
        volume
            .chart("Requests per second", GRID, times, volume.scale().ticks(2, n -> "" + (int) n))
            .layer(area)
            .layer(volume.area(RATE, 0).fill(area.ref()))
            .line(RATE, path -> animate(path, 2.3));
    distribution = new ServiceDistribution(series, divisions);
    peak = populated.samples().stream().max(Comparator.comparingLong(s -> s.value().p95()));
    var time = series.window();
    totals =
        row()
            .role(Role.GROUP)
            .ariaLabel("Selected interval")
            .child(strong(clock(time.start()) + " – " + clock(time.end())))
            .child(
                small(
                        series.samples().size()
                            + " of "
                            + (time.duration() + 1)
                            + " seconds reported")
                    .textColor(DIM));
    if (!series.samples().isEmpty()) {
      long requests = distribution.heat.total().size();
      int errors = series.samples().stream().mapToInt(s -> s.value().failed()).sum();
      totals.child(
          strong(requests + " requests · " + errors + (errors == 1 ? " error" : " errors")));
    }
  }

  static SeriesChart<Report> overview(TimeSeries<Report> data) {
    var plot = new SeriesPlot<>(data, new LinearScale(0, 800), WIDTH, 58);
    return plot.chart(
            "Latency overview", GRID, data.window().ticks(2, ServiceFeed::clock), List.of())
        .layer(plot.area(P95, 0).fill(MINT).opacity(.12))
        .line(P95);
  }

  boolean matches(TimeSeries<Report> data, int ticks) {
    return data == series && divisions == ticks;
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
      Optional<Sample<Report>> active,
      Optional<Sample<Report>> pinned,
      Function<TagElement, IntoElement> bind) {
    var header = row().child(strong(chart.title())).child(chart.legend(active).fontSize(px(14)));
    var body = chart.layout(active, svg -> bind.apply(guides(svg, chart.plot(), active, pinned)));
    return box(header).child(body.fontSize(px(11)).textColor(DIM).mt(px(18)));
  }

  static TagElement guides(
      TagElement svg,
      TimePlot plot,
      Optional<Sample<Report>> active,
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
    return div(heading)
        .p(px(16))
        .bg(PANEL)
        .border(Border.hairline(GRID))
        .rounded(px(13))
        .minInlineSize(zero());
  }

  TagElement observations(boolean includeRows) {
    var disclosure =
        details(
                summary("View samples · " + series.samples().size() + " seconds reported")
                    .cursor(Cursor.POINTER)
                    .py(px(10))
                    .textColor(DIM))
            .minInlineSize(zero());
    if (includeRows) {
      if (rows == null) {
        rows = samples().intoElement();
      }
      disclosure.child(rows);
    }
    return disclosure;
  }

  private TagElement samples() {
    var headers = tr(th("Time"), th("Requests"), th("p50"), th("p95"), th("Errors"), th("Slowest"));
    for (var bucket : distribution.heat.histogram()) {
      headers.child(th(bucket.label() + " ms"));
    }
    var body = tbody();
    for (var sample : series.samples().reversed()) {
      var data = sample.value();
      var row =
          tr(
              th(clock(sample.time())).attr("scope", "row"),
              td("" + data.requests()),
              td(data.hasMatches() ? "" + data.median() : "—"),
              td(data.hasMatches() ? "" + data.p95() : "—"),
              td("" + data.failed()),
              td(data.hasMatches() ? "" + data.longest() : "—"));
      for (var bucket : distribution.heat.series().at(sample.time()).orElseThrow().value()) {
        row.child(td(Long.toString(bucket.count())));
      }
      body.child(row.key(Long.toString(sample.time())));
    }
    var grid =
        div(table(
                    caption("Observed seconds, newest first").textAlign(TextAlign.START),
                    thead(headers),
                    body)
                .inlineSize(pct(100))
                .minInlineSize(px(930))
                .textAlign(TextAlign.END)
                .fontSize(px(14)))
            .overflowX(Overflow.AUTO)
            .tabIndex(0)
            .maxBlockSize(px(248));
    return div(
            small(
                    "Durations are in milliseconds. A dash means no matching requests. The last columns count requests in each latency band.")
                .textColor(DIM),
            grid)
        .grid()
        .gap(px(8))
        .gridColumns(TrackList.of(GridTrack.flexible()));
  }
}
