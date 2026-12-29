package dev.nthings.site.lab.otlp;

import static dev.nthings.site.lab.BenchFrame.choice;
import static dev.nthings.site.lab.BenchFrame.column;
import static dev.nthings.site.lab.BenchFrame.scroller;
import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

import dev.nthings.site.design.Look;
import dev.nthings.site.lab.Wiring;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.browser.TimeCursor;
import dev.nthings.tessera.components.Icon;
import dev.nthings.tessera.core.*;
import dev.nthings.tessera.css.*;
import dev.nthings.tessera.visualization.*;
import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.time.Duration;
import java.util.Comparator;
import java.util.Optional;
import java.util.function.Consumer;

/// One clock, time window and selection for both the shop's latency and traffic.
final class CheckoutChart {
  private final Station station;
  private final Consumer<Journey> inspect;
  private final SeriesView<CheckoutHistory> view;
  private final TimeCursor cursor = new TimeCursor();
  private final ElementRef panel = ElementRef.scoped("checkout-history");
  private final ElementRef latency = ElementRef.scoped("checkout-latency");
  private final ElementRef traffic = ElementRef.scoped("checkout-traffic");
  private boolean tableOpen;

  CheckoutChart(Station station, long now, Consumer<Journey> inspect) {
    this.station = station;
    this.inspect = inspect;
    view = new SeriesView<>(station.checkouts(now));
  }

  private void refresh() {
    view.update(station.checkouts(System.currentTimeMillis() / 1000));
  }

  private void toggle() {
    if (view.following()) {
      view.pause();
    } else {
      cursor.clear();
      refresh();
      view.follow();
    }
  }

  private void zoom() {
    cursor.clear();
    var range = view.viewport();
    var full = range.domain();
    if (range.window().equals(full)) {
      long end =
          view.pinned()
              .filter(p -> p.time() >= full.start() && p.time() <= full.end())
              .map(p -> Math.clamp(p.time() + 7, full.start() + 14, full.end()))
              .orElse(full.end());
      view.navigate(range.brush(end - 14, end));
    } else {
      view.navigate(range.reset());
    }
  }

  private void open(Sample<CheckoutHistory> sample) {
    cursor.clear();
    view.pin(sample);
    inspect.accept(station.lastKnown(sample.value().slowest()));
  }

  private static TagElement row() {
    return div().flex().flexWrap().itemsCenter().gap(rem(.5));
  }

  IntoElement markup(Wiring wiring, String selected) {
    var data = view.visible();
    var all = data.samples();
    var live = wiring != Wiring.INERT;
    var pinned = view.pinned().filter(p -> p.value().slowest().id().equals(selected));
    if (pinned.isEmpty()) {
      view.unpin();
    }
    var current = cursor.preview(data).or(() -> data.nearest(data.window().end()));
    var peak = all.stream().max(Comparator.comparingDouble(s -> s.value().peakMillis()));
    var title = row().justifyBetween().child(h3("Checkout history"));
    if (live) {
      var controls =
          row()
              .child(
                  wiring.button(
                      choice(view.following() ? "Pause history" : "Follow latest"), this::toggle))
              .child(
                  wiring.button(
                      choice(
                          data.window().equals(view.overview().window())
                              ? "15 seconds"
                              : "Full minute"),
                      this::zoom));
      var open = choice("Open slowest checkout");
      if (peak.isEmpty()) {
        open.boolAttr("disabled");
      }
      controls.child(wiring.button(open, () -> peak.ifPresent(this::open)));
      title.child(controls);
    }
    var count = all.stream().mapToInt(s -> s.value().requests()).sum();
    var errors = all.stream().mapToInt(s -> s.value().errors()).sum();
    var stats =
        row()
            .justifyBetween()
            .child(
                small(
                        (live ? view.following() ? "Live" : "Paused" : "Recorded")
                            + " · "
                            + count
                            + (count == 1 ? " checkout" : " checkouts")
                            + " · "
                            + errors
                            + (errors == 1 ? " error" : " errors"))
                    .tabularNums())
            .child(
                small(current.map(CheckoutChart::describe).orElse("Waiting for a checkout"))
                    .tabularNums());
    var high = Math.max(1, all.stream().mapToInt(s -> s.value().requests()).max().orElse(0));
    var chart =
        section(
                title,
                stats.mt(rem(.75)),
                surface(wiring, data, true, 3000, current, pinned),
                surface(wiring, data, false, high + 1, current, pinned),
                row()
                    .justifyBetween()
                    .child(small(clock(data.window().start())))
                    .child(small("UTC"))
                    .child(small(clock(data.window().end())))
                    .tabularNums()
                    .textColor(Tokens.TEXT_MUTED))
            .id(panel)
            .ariaLabel("Checkout history")
            .attr("class", "history")
            .mt(rem(2));
    if (live) {
      chart.child(
          row()
              .justifyBetween()
              .mt(rem(.5))
              .child(
                  small(
                          "Move across either chart or use the arrow keys. Click or press Enter to open that second’s slowest trace.")
                      .textColor(Tokens.TEXT_MUTED))
              .child(
                  wiring.button(
                      choice(tableOpen ? "Hide samples" : "Show samples").ariaExpanded(tableOpen),
                      () -> tableOpen = !tableOpen)));
      if (tableOpen) {
        chart.child(samples(wiring, data));
      }
    } else {
      chart.child(details(summary("Checkout samples"), samples(wiring, data)));
    }
    return chart;
  }

  private static TagElement legend(String label, CssColor color) {
    return strong(label)
        .textColor(Tokens.TEXT_PRIMARY)
        .borderInlineStart(Border.solid(px(4), color))
        .ps(px(5));
  }

  private IntoElement surface(
      Wiring wiring,
      TimeSeries<CheckoutHistory> data,
      boolean timing,
      int ceiling,
      Optional<Sample<CheckoutHistory>> current,
      Optional<Sample<CheckoutHistory>> pinned) {
    var plot = new SeriesPlot<>(data, new LinearScale(0, ceiling), 960, timing ? 104 : 56);
    var label = timing ? "Checkout latency" : "Checkouts per second";
    var color = timing ? Look.SIGNAL_LINE : Look.PAD;
    var header =
        row()
            .justifyBetween()
            .mt(rem(.75))
            .child(
                timing
                    ? small(
                        legend("Peak", Look.SIGNAL_LINE),
                        span(" and "),
                        legend("mean", Look.TRACE),
                        span(" latency"))
                    : small(
                        legend(label, color),
                        span(" · "),
                        span("Errors").textColor(Tokens.STATUS_DANGER_TEXT)))
            .child(
                small(timing ? "0 – " + ceiling / 1000 + " s · 1 s dashed" : "0 – " + ceiling)
                    .tabularNums()
                    .textColor(Tokens.TEXT_MUTED));
    var svg =
        plot.svg(label)
            .role(Role.IMG)
            .block()
            .inlineSize(pct(100))
            .blockSize(px(plot.height()))
            .bg(Look.PACKAGE)
            .on(State.FOCUS_VISIBLE, s -> s.outline(Border.solid(px(2), Look.SIGNAL_LINE)));
    for (var tick : data.window().ticks(4, CheckoutChart::clock)) {
      var x = plot.x(tick.value());
      svg.child(Icon.line(x, 0, x, plot.height()).stroke(Look.PACKAGE_EDGE).nonScalingStroke());
    }
    if (timing) {
      var threshold = plot.y(1000);
      svg.child(
          Icon.line(0, threshold, plot.width(), threshold)
              .stroke(Look.PACKAGE_EDGE)
              .nonScalingStroke()
              .strokeDashes(5, 4));
      var fill =
          el(SvgTag.LINEAR_GRADIENT)
              .attr("x2", "0%")
              .attr("y2", "100%")
              .children(
                  el(SvgTag.STOP).attr("offset", "0").stopColor(color).attr("stop-opacity", ".48"),
                  el(SvgTag.STOP).attr("offset", "1").stopColor(color).attr("stop-opacity", ".05"));
      svg.child(el(SvgTag.DEFS).child(fill))
          .child(
              plot.band(CheckoutHistory::meanMillis, CheckoutHistory::peakMillis).fill(fill.ref()))
          .child(plot.line(CheckoutHistory::meanMillis).stroke(Look.TRACE).strokeWidth(px(2)))
          .child(plot.line(CheckoutHistory::peakMillis).stroke(color).strokeWidth(px(3)));
    } else {
      svg.child(plot.step(CheckoutHistory::requests).stroke(color).strokeWidth(px(3)));
    }
    // The shop often sends one isolated checkout. A stem keeps it legible at phone widths
    // without connecting it across seconds with no traffic.
    var points = data.samples();
    for (int i = 0; i < points.size(); i++) {
      var sample = points.get(i);
      double x = plot.x(sample.time());
      if ((i == 0 || points.get(i - 1).time() < sample.time() - 1)
          && (i + 1 == points.size() || points.get(i + 1).time() > sample.time() + 1)) {
        double y = plot.y(timing ? sample.value().peakMillis() : sample.value().requests());
        svg.child(
            Icon.line(x, y, x, plot.height())
                .stroke(color)
                .nonScalingStroke()
                .strokeWidth(px(3))
                .opacity(.55));
      }
      if (!timing && sample.value().errors() > 0) {
        svg.child(
            Icon.line(x, plot.height() - 7, x, plot.height())
                .stroke(Tokens.STATUS_DANGER)
                .nonScalingStroke()
                .strokeWidth(px(4)));
      }
    }
    pinned
        .filter(p -> p.time() >= data.window().start() && p.time() <= data.window().end())
        .ifPresent(p -> {
          var x = plot.x(p.time());
          svg.child(
              Icon.line(x, 0, x, plot.height())
                  .stroke(Look.TRACE)
                  .nonScalingStroke()
                  .strokeWidth(px(3)));
        });
    var frame = div().relative().border(Border.hairline(Look.PACKAGE_EDGE)).mt(rem(.25));
    current.ifPresent(sample -> {
      var x = plot.x(sample.time());
      var y = plot.y(timing ? sample.value().peakMillis() : sample.value().requests());
      svg.child(
          Icon.line(x, 0, x, plot.height())
              .stroke(Tokens.TEXT_PRIMARY)
              .nonScalingStroke()
              .strokeDashes(4, 3));
      frame.child(
          span()
              .absolute()
              .ariaHidden(true)
              .pointerEventsNone()
              .inlineSize(px(10))
              .blockSize(px(10))
              .rounded(pct(50))
              .bg(color)
              .border(Border.solid(px(2), Look.PACKAGE))
              .transform(Transform.translateX(pct(-50)).then(Transform.translateY(pct(-50))))
              .live(s -> s.insetInlineStart(pct(100 * x / plot.width())).insetBlockStart(px(y))));
    });
    frame.child(
        wiring.enhance(
            svg,
            (root, tag) -> {
              var bound =
                  cursor.bind(
                      root,
                      timing ? latency : traffic,
                      tag.cursor(Cursor.POINTER),
                      plot,
                      CheckoutChart::describe,
                      this::open);
              if (timing && view.following()) {
                bound.child(
                    Live.effect(
                        "checkout-clock",
                        owner ->
                            owner.visibleInterval(panel, Duration.ofSeconds(1), this::refresh)));
              }
              return bound;
            }));
    return div(header, frame);
  }

  private IntoElement samples(Wiring wiring, TimeSeries<CheckoutHistory> data) {
    var body = tbody();
    for (var sample : data.samples().reversed()) {
      var second = sample.value();
      var at = clock(sample.time());
      var open =
          wiring == Wiring.INERT
              ? span(at)
              : wiring.button(
                  choice(at).ariaLabel("Open slowest checkout at " + at + " UTC"),
                  () -> open(sample));
      body.child(
          tr(
                  th(open).attr("scope", "row"),
                  td(Integer.toString(second.requests())),
                  td(Integer.toString(second.errors())),
                  td(Math.round(second.meanMillis()) + " ms"),
                  td(Math.round(second.peakMillis()) + " ms"))
              .key(Long.toString(sample.time())));
    }
    return scroller(
        "Checkout samples",
        table(
            thead(
                tr(
                    column("UTC"),
                    column("Checkouts"),
                    column("Errors"),
                    column("Mean"),
                    column("Peak"))),
            body));
  }

  private static String describe(Sample<CheckoutHistory> sample) {
    var second = sample.value();
    return clock(sample.time())
        + " · "
        + second.requests()
        + " / s · "
        + second.errors()
        + (second.errors() == 1 ? " error" : " errors")
        + " · mean "
        + Math.round(second.meanMillis())
        + " ms · peak "
        + Math.round(second.peakMillis())
        + " ms";
  }

  private static String clock(long time) {
    return two(time / 3600 % 24) + ":" + two(time / 60 % 60) + ":" + two(time % 60);
  }

  private static String two(long number) {
    return number < 10 ? "0" + number : Long.toString(number);
  }
}
