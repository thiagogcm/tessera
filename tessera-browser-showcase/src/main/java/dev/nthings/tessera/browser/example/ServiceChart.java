package dev.nthings.tessera.browser.example;

import static dev.nthings.tessera.browser.example.ServiceFeed.clock;
import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssColor.srgb;
import static dev.nthings.tessera.css.CssLength.*;

import dev.nthings.tessera.browser.example.ServiceFeed.Report;
import dev.nthings.tessera.components.Icon;
import dev.nthings.tessera.core.IntoElement;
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
import dev.nthings.tessera.css.Media;
import dev.nthings.tessera.css.Overflow;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.TextAlign;
import dev.nthings.tessera.css.TrackList;
import dev.nthings.tessera.css.Transform;
import dev.nthings.tessera.visualization.LinearScale;
import dev.nthings.tessera.visualization.SeriesPlot;
import dev.nthings.tessera.visualization.TimeSeries;
import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.util.Optional;
import java.util.function.BiFunction;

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
  private static final int WIDTH = 960;
  private static final Animation ENTER =
      Animation.of(
          Keyframes.named("monitor-line")
              .start(s -> s.strokeDashOffset(1))
              .end(s -> s.strokeDashOffset(0)),
          CssDuration.ms(540),
          Easing.linear());
  private final TimeSeries<Report> series;
  private final Sample<Report> active;
  private final int divisions;
  private final Optional<Sample<Report>> pinned;

  ServiceChart(
      TimeSeries<Report> series,
      Sample<Report> active,
      Optional<Sample<Report>> pinned,
      int divisions) {
    this.series = series;
    this.active = active;
    this.divisions = divisions;
    this.pinned = pinned;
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

  enum Metric {
    LATENCY,
    TRAFFIC
  }

  private SeriesPlot<Report> plot(Metric metric) {
    return metric == Metric.LATENCY
        ? new SeriesPlot<>(series, new LinearScale(0, 800), WIDTH, 192)
        : new SeriesPlot<>(series, new LinearScale(0, 240), WIDTH, 94);
  }

  TagElement chart(Metric metric, BiFunction<SeriesPlot<Report>, TagElement, IntoElement> bind) {
    boolean latency = metric == Metric.LATENCY;
    var plot = plot(metric);
    var color = latency ? MINT : GOLD;
    var sample = active.value();
    var title = latency ? "Response time" : "Requests per second";
    var header = row().child(strong(title).fontSize(px(16)));
    var reading = row();
    if (latency) {
      reading.child(small("p50  " + sample.median() + " ms").textColor(BLUE));
    }
    reading.child(
        strong(latency ? "p95  " + sample.p95() + " ms" : sample.requests() + " req/s")
            .textColor(color));
    header.child(reading);
    var surface =
        plot.svg(title)
            .block()
            .inlineSize(pct(100))
            .blockSize(px(plot.height()))
            .on(State.FOCUS_VISIBLE, s -> s.outline(Border.solid(px(2), color)));
    var gradient =
        el(SvgTag.LINEAR_GRADIENT)
            .attr("x2", "0%")
            .attr("y2", "100%")
            .children(
                el(SvgTag.STOP).attr("offset", "0").stopColor(color).attr("stop-opacity", ".5"),
                el(SvgTag.STOP).attr("offset", "1").stopColor(color).attr("stop-opacity", ".035"));
    var clip = el(SvgTag.CLIP_PATH).child(Icon.rect(0, 0, WIDTH, plot.height(), 0));
    surface.child(el(SvgTag.DEFS).children(gradient, clip));
    var labels = div().relative().ariaHidden(true).fontSize(px(11)).textColor(DIM);
    for (var tick : plot.scale().ticks(latency ? 4 : 2, n -> Integer.toString((int) n))) {
      var y = plot.y(tick.value());
      surface.child(Icon.line(0, y, WIDTH, y).stroke(GRID).nonScalingStroke());
      labels.child(
          span(tick.label())
              .absolute()
              .insetInlineEnd(px(9))
              .insetBlockStart(px(y))
              .transform(Transform.translateY(pct(-50))));
    }
    var axis = div().relative().blockSize(px(18)).fontSize(px(11)).textColor(DIM).ariaHidden(true);
    for (var tick : series.window().ticks(divisions, ServiceFeed::clock)) {
      double position = tick.position();
      var x = plot.x(tick.value());
      surface.child(
          Icon.line(x, 0, x, plot.height()).stroke(GRID).nonScalingStroke().strokeDashes(2, 4));
      axis.child(
          span(tick.label())
              .absolute()
              .transform(Transform.translateX(pct(position == 0 ? 0 : position == 1 ? -100 : -50)))
              .live(s -> s.insetInlineStart(pct(100 * position))));
    }
    var marks = el(SvgTag.G).clipPath(clip.ref());
    if (latency) {
      marks
          .child(plot.band(Report::median, Report::p95).fill(gradient.ref()))
          .child(line(plot.line(Report::median), BLUE, 1.8))
          .child(line(plot.line(Report::p95), MINT, 2.7));
    } else {
      marks
          .child(plot.area(Report::requests, 0).fill(gradient.ref()))
          .child(line(plot.line(Report::requests), GOLD, 2.3));
    }
    surface.child(marks);
    pinned
        .filter(p -> p.time() >= series.window().start() && p.time() <= series.window().end())
        .ifPresent(p -> {
          var at = plot.x(p.time());
          surface.child(
              Icon.line(at, 0, at, plot.height())
                  .attr("class", "pin")
                  .stroke(RED)
                  .strokeWidth(px(2))
                  .nonScalingStroke());
        });
    var x = plot.x(active.time());
    surface.child(
        Icon.line(x, 0, x, plot.height())
            .stroke(INK)
            .nonScalingStroke()
            .strokeWidth(px(1.5))
            .strokeDashes(4, 3));
    double y = plot.y(latency ? sample.p95() : sample.requests());
    var point =
        span()
            .absolute()
            .inlineSize(px(11))
            .blockSize(px(11))
            .rounded(pct(50))
            .bg(color)
            .border(Border.solid(px(2), BASE))
            .ariaHidden(true)
            .pointerEventsNone()
            .transform(Transform.translateX(pct(-50)).then(Transform.translateY(pct(-50))))
            .live(s -> s.insetInlineStart(pct(100 * x / WIDTH)).insetBlockStart(px(y)));
    var chart = div(bind.apply(plot, surface), point).relative().minInlineSize(zero());
    return div(
            header,
            div(labels, chart, div(), axis)
                .grid()
                .gridColumns(TrackList.of(px(37), GridTrack.flexible()))
                .rowGap(px(10))
                .mt(px(18)))
        .p(px(16))
        .bg(PANEL)
        .border(Border.hairline(GRID))
        .rounded(px(13))
        .minInlineSize(zero());
  }

  private static TagElement line(TagElement path, CssColor color, double width) {
    return path.stroke(color)
        .strokeWidth(px(width))
        .attr("pathLength", "1")
        .strokeDashes(1, 1)
        .animation(ENTER)
        .on(Media.FORCED_COLORS, s -> s.stroke(CssColor.currentColor()));
  }

  TagElement observations() {
    var body = tbody();
    for (var sample : series.samples().reversed()) {
      var data = sample.value();
      body.child(
          tr(
                  th(clock(sample.time())).attr("scope", "row"),
                  td("" + data.requests()),
                  td("" + data.median()),
                  td("" + data.p95()),
                  td("" + data.failed()),
                  td("" + data.longest()))
              .key(Long.toString(sample.time())));
    }
    return details(
            summary("View samples · " + series.samples().size() + " seconds reported")
                .cursor(Cursor.POINTER)
                .py(px(10))
                .textColor(DIM),
            div(table(
                        caption("Observed seconds, newest first. Durations in milliseconds."),
                        thead(
                            tr(
                                th("Time"),
                                th("Requests"),
                                th("p50"),
                                th("p95"),
                                th("Errors"),
                                th("Slowest"))),
                        body)
                    .inlineSize(pct(100))
                    .textAlign(TextAlign.END)
                    .fontSize(px(14)))
                .overflowX(Overflow.AUTO)
                .tabIndex(0)
                .maxBlockSize(px(248)))
        .minInlineSize(zero());
  }
}
