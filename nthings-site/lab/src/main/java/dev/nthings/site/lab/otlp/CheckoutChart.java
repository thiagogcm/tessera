package dev.nthings.site.lab.otlp;

import static dev.nthings.site.lab.BenchFrame.*;
import static dev.nthings.site.lab.otlp.CheckoutPlots.*;
import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

import dev.nthings.site.design.Look;
import dev.nthings.site.lab.Wiring;
import dev.nthings.tessera.browser.*;
import dev.nthings.tessera.core.*;
import dev.nthings.tessera.css.*;
import dev.nthings.tessera.visualization.*;
import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/// One clock, time window and selection for both the shop's latency and traffic.
final class CheckoutChart {
  private final Station station;
  private final Consumer<Journey> inspect;
  private final SeriesView<CheckoutHistory> view;
  private final TimeCursor cursor = new TimeCursor();
  private final TimeBrush brush;
  private final ElementRef panel = ElementRef.scoped("checkout-history");
  private final ElementRef latency = ElementRef.scoped("checkout-latency");
  private final ElementRef traffic = ElementRef.scoped("checkout-traffic");
  private final ElementRef keys = ElementRef.scoped("checkout-keys");
  private Optional<Sample<CheckoutHistory>> pinned = Optional.empty();
  private CheckoutPlots plots;
  private @Nullable SeriesChart<CheckoutHistory> overview;
  private boolean tableOpen;

  CheckoutChart(Station station, long now, Consumer<Journey> inspect) {
    this.station = station;
    this.inspect = inspect;
    view = station.checkouts(now).regular(1).view();
    plots = new CheckoutPlots(view);
    brush =
        TimeBrush.svg(
            WIDTH,
            (_, point) -> {
              var range = view.viewport();
              var time = range.domain().timeAt(point.x() / WIDTH);
              view.navigate(
                  range.centered(
                      time,
                      range.window().equals(range.domain()) ? 14 : range.window().duration()));
            });
  }

  private void refresh() {
    if (!brush.dragging()) view.update(station.checkouts(System.currentTimeMillis() / 1000));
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
    var range = view.viewport();
    var full = range.domain();
    long at = pinned.map(Sample::time).filter(full::contains).orElse(full.end());
    view.navigate(range.window().equals(full) ? range.centered(at, 14) : range.reset());
    cursor.clear();
  }

  private void open(Sample<CheckoutHistory> sample) {
    view.pause();
    cursor.seek(sample.time());
    pinned = Optional.of(sample);
    inspect.accept(station.lastKnown(sample.value().slowest()));
  }

  private static TagElement row() {
    return div().flex().flexWrap().itemsCenter().gap(rem(.5)).justifyBetween();
  }

  IntoElement markup(Wiring wiring, String selected) {
    var data = view.visible().series();
    if (plots.data != data) {
      if (!plots.data.window().equals(data.window()) && !view.following()) cursor.clear();
      plots = new CheckoutPlots(view);
    }
    pinned = pinned.filter(p -> p.value().slowest().id().equals(selected));
    boolean live = wiring != Wiring.INERT;
    var title = row().child(h3("Checkout history"));
    if (live) {
      var peak = plots.peak;
      var open = choice("Open slowest checkout");
      if (peak.isEmpty()) open.boolAttr("disabled");
      title.child(
          row()
              .child(
                  wiring.button(
                      choice(view.following() ? "Pause history" : "Follow latest"), this::toggle))
              .child(
                  wiring.button(
                      choice(
                          data.window().equals(view.viewport().domain())
                              ? "15 seconds"
                              : "Full minute"),
                      this::zoom))
              .child(wiring.button(open, () -> peak.ifPresent(this::open))));
    }
    var current = cursor.current(data);
    var chart =
        section(
                title,
                small(
                        (live ? view.following() ? "Live" : "Paused" : "Recorded")
                            + " · "
                            + plots.totals)
                    .block()
                    .mt(rem(.75))
                    .tabularNums())
            .id(panel)
            .ariaLabel("Checkout history")
            .attr("class", "history")
            .mt(rem(2))
            .minInlineSize(zero());
    if (live) {
      chart.child(small(plots.comparison).block().tabularNums().textColor(Tokens.TEXT_MUTED));
    }
    chart.child(
        small(current.map(plots::describe).orElse("Waiting for a checkout"))
            .block()
            .tabularNums()
            .mt(rem(.5)));
    if (live) {
      chart.child(wiring.enhance(div(), this::interactive));
    } else {
      chart.child(charts(null));
    }
    chart.child(
        small(
                "UTC · Dashed rule at 1 s · Red ticks mark errors"
                    + (plots.previous.isPresent()
                        ? " · Dotted lines show the preceding period"
                        : ""))
            .textColor(Tokens.TEXT_MUTED));
    if (live) {
      chart.child(
          row()
              .mt(rem(.5))
              .child(
                  small(
                          "Use arrows to explore either chart. Click or press Enter to inspect a second’s slowest trace.")
                      .id(keys)
                      .textColor(Tokens.TEXT_MUTED))
              .child(
                  wiring.button(
                      choice(tableOpen ? "Hide samples" : "Show samples").ariaExpanded(tableOpen),
                      () -> tableOpen = !tableOpen)));
      if (tableOpen) {
        chart.child(
            small(
                    "Use Up and Down to move between rows, Home and End to jump and Enter to open a trace.")
                .textColor(Tokens.TEXT_MUTED));
        chart.child(samples(wiring));
      }
    } else {
      chart.child(details(summary("Checkout samples"), samples(wiring)));
    }
    return chart;
  }

  private LiveContent interactive(BrowserRoot root, TagElement host) {
    var data = view.overview().series();
    if (overview == null || overview.plot().series() != data)
      overview = CheckoutPlots.overview(data);
    var range = brush.overview(root, overview, view, Look.SIGNAL_LINE);
    var content =
        LiveElement.of(host)
            .child(
                Live.compose(at -> {
                  var binding =
                      cursor
                          .link(root, at, plots.data, this::open)
                          .tooltip((hint, sample) ->
                              hint.text(plots.describe(sample))
                                  .tabularNums()
                                  .maxInlineSize(CssLength.min(dvw(85), rem(23))));
                  return div(
                      div(at.place(range)).fontSize(px(11)).mt(rem(.75)),
                      row()
                          .child(endpoint(at, "From", TimeSlider.START))
                          .child(endpoint(at, "To", TimeSlider.END)),
                      small("Drag across the minute to compare a range, or tap to center it.")
                          .textColor(Tokens.TEXT_MUTED),
                      charts(binding));
                }));
    if (view.following()) {
      content.child(
          Live.effect(
              "checkout-clock",
              owner -> owner.visibleInterval(panel, Duration.ofSeconds(1), this::refresh)));
    }
    return content;
  }

  private IntoElement endpoint(Placer<LiveContent> at, String name, TimeSlider end) {
    return label(
            small(
                    name
                        + " · "
                        + clock(
                            end == TimeSlider.START
                                ? view.viewport().window().start()
                                : view.viewport().window().end()))
                .tabularNums(),
            at.place(
                end.bind(
                    input(InputType.RANGE).ariaLabel(name + " UTC").accentColor(Look.SIGNAL_LINE),
                    view,
                    CheckoutPlots::clock)))
        .flex()
        .itemsCenter()
        .gap(rem(.5));
  }

  private IntoElement charts(TimeCursor.@Nullable Binding<CheckoutHistory> binding) {
    return div(surface(plots.latency, latency, binding), surface(plots.traffic, traffic, binding));
  }

  private IntoElement surface(
      SeriesChart<CheckoutHistory> chart,
      ElementRef id,
      TimeCursor.@Nullable Binding<CheckoutHistory> binding) {
    var current = cursor.current(plots.data);
    var header =
        row()
            .mt(rem(.75))
            .child(strong(chart.title()))
            .child(chart.legend(current).fontSize(rem(.875)));
    var plot = chart.plot();
    var frame =
        chart.layout(
            current,
            svg -> {
              svg.bg(Look.PACKAGE)
                  .on(State.FOCUS_VISIBLE, s -> s.outline(Border.solid(px(2), Look.SIGNAL_LINE)));
              pinned
                  .filter(p -> plot.window().contains(p.time()))
                  .ifPresent(
                      p -> svg.child(plot.rule(p.time()).stroke(Look.TRACE).strokeWidth(px(3))));
              current.ifPresent(p ->
                  svg.child(plot.rule(p.time()).stroke(Tokens.TEXT_PRIMARY).strokeDashes(4, 3)));
              if (binding == null) return svg;
              return binding.plot(id, plot, plots::describe).apply(svg.ariaDescribedBy(keys));
            });
    return div(
        header,
        frame
            .gridColumns(TrackList.of(rem(1.75), GridTrack.flexible()))
            .fontSize(px(11))
            .tabularNums()
            .mt(rem(.25)));
  }

  private IntoElement samples(Wiring wiring) {
    var headers =
        tr(column("UTC"), column("Checkouts"), column("Errors"), column("Mean"), column("Peak"));
    plots.previous.ifPresent(_ -> headers.child(column("Previous period")));
    var body = tbody();
    var position = cursor.position(plots.data);
    var rows = new HashMap<Long, ElementRef>();
    for (var sample : plots.data.samples().reversed()) {
      var second = sample.value();
      var at = clock(sample.time());
      boolean current = position.filter(p -> p.time() == sample.time()).isPresent();
      var open = wiring == Wiring.INERT ? span(at) : entry(wiring, rows, sample, current);
      var row =
          tr(
              th(open).attr("scope", "row"),
              td(Integer.toString(second.requests())),
              td(Integer.toString(second.errors())),
              td(MEAN.reading(second)),
              td(PEAK.reading(second)));
      plots.previous.ifPresent(p -> row.child(td(prior(p, sample.time()))));
      body.child(row.key(Long.toString(sample.time())));
    }
    return scroller("Checkout samples", table(thead(headers), body)).maxBlockSize(rem(20));
  }

  /// Keep a single entry point in the newest-first table. Arrow keys follow actual reports,
  /// skipping seconds with no checkouts. Pause before a focused row can roll out of the minute.
  private IntoElement entry(
      Wiring wiring, Map<Long, ElementRef> rows, Sample<CheckoutHistory> sample, boolean current) {
    long time = sample.time();
    var ref = ElementRef.scoped("checkout-" + time);
    rows.put(time, ref);
    var control =
        choice(clock(time))
            .id(ref)
            .tabIndex(current ? 0 : -1)
            .ariaLabel("Open slowest checkout at " + plots.describe(sample));
    if (current) control.ariaCurrent(AriaCurrent.TRUE);
    var data = plots.data;
    return wiring.enhance(
        control,
        (root, button) ->
            LiveElement.of(button)
                .onClick(root.update(() -> open(sample)))
                .on(
                    Events.FOCUS,
                    _ ->
                        root.update(
                                () -> {
                                  view.pause();
                                  cursor.seek(time);
                                })
                            .run())
                .on(
                    Events.KEYDOWN,
                    event -> {
                      if (event.composing() || event.altKey() || event.metaKey() || event.ctrlKey())
                        return;
                      var target =
                          switch (event.key()) {
                            case "ArrowDown" -> data.step(time, -1);
                            case "ArrowUp" -> data.step(time, 1);
                            case "Home" -> data.latest();
                            case "End" -> Optional.of(data.samples().getFirst());
                            default -> null;
                          };
                      if (target != null) {
                        event.preventDefault();
                        target.ifPresent(next -> root.services().focus(rows.get(next.time())));
                      }
                    }));
  }
}
