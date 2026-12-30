package dev.nthings.site.lab.otlp;

import static dev.nthings.site.lab.BenchFrame.*;
import static dev.nthings.site.lab.otlp.CheckoutPlots.*;
import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

import dev.nthings.site.design.Look;
import dev.nthings.site.lab.Wiring;
import dev.nthings.site.lab.otlp.CheckoutHistory.Filter;
import dev.nthings.site.lab.otlp.CheckoutHistory.Order;
import dev.nthings.tessera.browser.*;
import dev.nthings.tessera.core.*;
import dev.nthings.tessera.css.*;
import dev.nthings.tessera.visualization.*;
import dev.nthings.tessera.visualization.TimeSeries.Aligned;
import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import org.jspecify.annotations.Nullable;

/// One clock, time window and selection for both the shop's latency and traffic.
final class CheckoutChart {
  private final Station station;
  private final Consumer<Journey> inspect;
  private final LiveSeries<CheckoutHistory> live;
  private final SeriesView<CheckoutHistory> view;
  private final TimeCursor cursor;
  private final TimeBrush brush;
  private final ElementRef panel = ElementRef.scoped("checkout-history");
  private final ElementRef latency = ElementRef.scoped("checkout-latency");
  private final ElementRef traffic = ElementRef.scoped("checkout-traffic");
  private final ElementRef keys = ElementRef.scoped("checkout-keys");

  private Optional<Sample<Order>> pinned = Optional.empty();
  private Filter filter = Filter.ALL;
  private String chosen = "";
  private String notice = "";
  private final ElementRef picker = ElementRef.scoped("matching-checkouts");
  private ElementRef origin = latency;
  private CheckoutPlots plots;
  private @Nullable SeriesChart<CheckoutHistory> overview;
  private boolean tableOpen;

  CheckoutChart(Station station, LongSupplier clock, Consumer<Journey> inspect) {
    this.station = station;
    this.inspect = inspect;
    live = new LiveSeries<>(1, () -> station.checkouts(clock.getAsLong()));
    view = live.view();
    cursor = live.cursor();
    plots = new CheckoutPlots(view, filter);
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

  private void toggle() {
    live.toggle();
    if (view.following()) {
      station.resume();
      tableOpen = false;
      notice = "";
    }
  }

  private void filter(Filter next) {
    view.pause();
    filter = next;
    chosen = "";
    notice = "";
  }

  private void freeze() {
    view.pause();
    station.freeze(view.viewport().domain().end());
  }

  private void zoom() {
    var range = view.viewport();
    var full = range.domain();
    long at = pinned.map(Sample::time).filter(full::contains).orElse(full.end());
    view.navigate(range.window().equals(full) ? range.centered(at, 14) : range.reset());
    cursor.clear();
  }

  private void open(Sample<Aligned<CheckoutHistory>> sample) {
    var pair = sample.value();
    var match = pair.current().or(pair::reference).orElseThrow();
    open(sample.time(), new Sample<>(match.time(), match.value().slowest()));
  }

  private void open(long cursorTime, Sample<Order> match) {
    var order = match.value();
    freeze();
    var trace = station.frozen(order.id());
    cursor.seek(cursorTime);
    chosen = order.id();
    if (trace == null) {
      notice = "Trace unavailable. This checkout still contributes to the totals.";
      return;
    }
    notice = "";
    pinned = Optional.of(match);
    inspect.accept(trace);
  }

  IntoElement returnLink(Wiring wiring) {
    if (pinned.isEmpty()) return fragment();
    return wiring.enhance(
        choice("Back to checkout history"),
        (root, button) ->
            LiveElement.of(button)
                .onClick(() -> {
                  var services = root.services();
                  var target =
                      view.following() || plots.readings.samples().isEmpty() ? panel : origin;
                  services.focus(target);
                  services.scrollIntoView(target);
                }));
  }

  private static TagElement row() {
    return div().flex().flexWrap().itemsCenter().gap(rem(.5)).justifyBetween();
  }

  IntoElement markup(Wiring wiring, String selected) {
    var data = view.visible().series();
    if (plots.source != data || !plots.filter.equals(filter)) {
      if (!plots.data.window().equals(data.window()) && !view.following()) cursor.clear();
      plots = new CheckoutPlots(view, filter);
      notice = "";
    }
    pinned = pinned.filter(p -> p.value().id().equals(selected));
    if (!view.following()) freeze();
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
              .child(
                  wiring.button(
                      open,
                      () ->
                          peak.ifPresent(sample -> {
                            origin = latency;
                            open(
                                sample.time(),
                                new Sample<>(sample.time(), sample.value().slowest()));
                          }))));
    }
    var current = cursor.current(plots.readings);
    var chart =
        section(
                title,
                live ? filters(wiring) : fragment(),
                small(
                        (live ? view.following() ? "Live" : "Paused" : "Recorded")
                            + " · "
                            + plots.totals
                            + " · before sampling")
                    .block()
                    .mt(rem(.75))
                    .tabularNums())
            .id(panel)
            .tabIndex(-1)
            .ariaLabel("Checkout history")
            .attr("class", "history")
            .mt(rem(2))
            .minInlineSize(zero());
    if (live) {
      chart.child(small(plots.comparison).block().tabularNums().textColor(Tokens.TEXT_MUTED));
    }
    chart.child(
        small(current.map(plots::describe).orElse("No matching checkouts in this interval"))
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
                          "Arrows pause and move between seconds. Enter opens the slowest match. Choose an individual checkout below.")
                      .id(keys)
                      .textColor(Tokens.TEXT_MUTED))
              .child(
                  wiring.button(
                      choice(tableOpen ? "Hide samples" : "Show samples").ariaExpanded(tableOpen),
                      () -> {
                        tableOpen = !tableOpen;
                        if (tableOpen) view.pause();
                      })));
      if (!view.following()) {
        cursor.position(plots.readings).ifPresent(sample -> chart.child(matches(wiring, sample)));
      }
      if (pinned.isPresent() && pinned.flatMap(plots::position).isEmpty()) {
        chart.child(
            small(
                    "Pinned checkout at "
                        + clock(pinned.orElseThrow().time())
                        + " UTC is outside the displayed results.")
                .block());
      }
      chart.child(small(notice).role(Role.STATUS).block());
      if (tableOpen) {
        chart.child(
            small(
                    "Use Up and Down to move between rows, Home and End to jump and Enter to open a trace.")
                .textColor(Tokens.TEXT_MUTED));
        chart.child(wiring.enhance(div(), this::sampleTable));
      }
    } else {
      chart.child(details(summary("Checkout samples"), samples(null)));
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
                          .link(
                              root,
                              at,
                              plots.readings,
                              sample -> {
                                origin = root.services().focused(traffic) ? traffic : latency;
                                open(sample);
                              })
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
    return content.child(
        live.watch("checkout-clock", panel, Duration.ofSeconds(1), brush::dragging));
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

  private IntoElement charts(TimeCursor.@Nullable Binding<Aligned<CheckoutHistory>> binding) {
    return PlotFrame.stack(
        surface(plots.latency, latency, binding), surface(plots.traffic, traffic, binding));
  }

  private TagElement surface(
      SeriesChart<CheckoutHistory> chart,
      ElementRef id,
      TimeCursor.@Nullable Binding<Aligned<CheckoutHistory>> binding) {
    var current = cursor.current(plots.readings);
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
                  .flatMap(plots::position)
                  .ifPresent(
                      time -> svg.child(plot.rule(time).stroke(Look.TRACE).strokeWidth(px(3))));
              current.ifPresent(p ->
                  svg.child(plot.rule(p.time()).stroke(Tokens.TEXT_PRIMARY).strokeDashes(4, 3)));
              if (binding == null) return svg;
              return binding.plot(id, plot, plots::describe).apply(svg.ariaDescribedBy(keys));
            });
    return PlotFrame.panel(header, frame.fontSize(px(11)).tabularNums().mt(rem(.25)));
  }

  private IntoElement filters(Wiring wiring) {
    var dependencies =
        select(option("", "All services"), option("stock", "Stock"), option("payment", "Payment"));
    var results =
        select(option("", "All outcomes"), option("error", "Error"), option("success", "Success"));
    var bands = select(option("", "All latencies"));
    for (var band : CheckoutHistory.BANDS.intervals()) {
      bands.child(option(Long.toString(band.first()), band.label() + " ms"));
    }
    var reset = choice("Clear filters");
    if (filter.equals(Filter.ALL)) reset.boolAttr("disabled");
    return row()
        .mt(rem(1))
        .role(Role.GROUP)
        .ariaLabel("Checkout filters")
        .child(
            field(
                "Slowest downstream service",
                wiring.edit(
                    dependencies.ariaLabel("Slowest downstream service"),
                    filter.service(),
                    value -> filter(new Filter(value, filter.outcome(), filter.band())))))
        .child(
            field(
                "Outcome",
                wiring.edit(
                    results.ariaLabel("Outcome"),
                    filter.outcome(),
                    value -> filter(new Filter(filter.service(), value, filter.band())))))
        .child(
            field(
                "Latency",
                wiring.edit(
                    bands.ariaLabel("Latency"),
                    filter.band().map(b -> Long.toString(b.first())).orElse(""),
                    value ->
                        filter(
                            new Filter(
                                filter.service(),
                                filter.outcome(),
                                value.isEmpty()
                                    ? Optional.empty()
                                    : Optional.of(
                                        CheckoutHistory.BANDS.bandOf(Long.parseLong(value))))))))
        .child(wiring.button(reset, () -> filter(Filter.ALL)));
  }

  private static TagElement field(String title, IntoElement control) {
    return label(small(title).textColor(Tokens.TEXT_MUTED), control)
        .grid()
        .gap(rem(.25))
        .minInlineSize(zero());
  }

  private IntoElement matches(Wiring wiring, Sample<Aligned<CheckoutHistory>> sample) {
    var orders = new ArrayList<Sample<Order>>();
    var options = select().id(picker).ariaLabel("Matching checkout");
    var pair = sample.value();
    pair.current().ifPresent(s -> addMatches(s, "Selected", orders, options));
    pair.reference().ifPresent(s -> addMatches(s, "Previous", orders, options));
    var match =
        orders.stream()
            .filter(o -> o.value().id().equals(chosen))
            .findFirst()
            .orElse(orders.getFirst());
    var order = match.value();
    var trace = station.frozen(order.id());
    var open = choice("Open trace");
    if (trace == null) open.boolAttr("disabled");
    return row()
        .mt(rem(.75))
        .role(Role.GROUP)
        .ariaLabel("Matching checkouts")
        .child(
            field(
                "Matching checkout",
                wiring.edit(
                    options,
                    order.id(),
                    value -> {
                      chosen = value;
                      notice = "";
                    })))
        .child(small(trace == null ? "Trace unavailable" : trace.state().label))
        .child(
            wiring.button(
                open,
                () -> {
                  origin = picker;
                  open(sample.time(), match);
                }));
  }

  private void addMatches(
      Sample<CheckoutHistory> sample,
      String period,
      List<Sample<Order>> orders,
      TagElement options) {
    for (var order : sample.value().orders()) {
      orders.add(new Sample<>(sample.time(), order));
      options.child(
          option(
              order.id(),
              period
                  + " · "
                  + clock(sample.time())
                  + " · "
                  + order.label()
                  + " · #"
                  + orders.size()
                  + (station.frozen(order.id()) == null ? " · unavailable" : "")));
    }
  }

  private LiveContent sampleTable(BrowserRoot root, TagElement host) {
    var buttons = cursor.rows(root);
    return LiveElement.of(host)
        .child(
            Live.compose(at ->
                samples(sample -> {
                  long time = sample.time();
                  var button =
                      choice(clock(time))
                          .ariaLabel(
                              (sample.value().current().isPresent()
                                      ? "Open slowest checkout at "
                                      : "Open previous checkout for ")
                                  + plots.describe(sample));
                  if (cursor.position(plots.readings).orElseThrow().time() == time)
                    button.ariaCurrent(AriaCurrent.TRUE);
                  return at.place(
                      buttons.button(
                          time,
                          button,
                          () -> {
                            origin = latency;
                            open(sample);
                          }));
                })));
  }

  private IntoElement samples(
      java.util.function.@Nullable Function<Sample<Aligned<CheckoutHistory>>, IntoElement>
          control) {
    var headers =
        tr(column("UTC"), column("Checkouts"), column("Errors"), column("Mean"), column("Peak"));
    plots.previous.ifPresent(_ -> headers.child(column("Previous period")));
    var body = tbody();
    for (var sample : plots.readings.samples().reversed()) {
      var time = control == null ? span(clock(sample.time())) : control.apply(sample);
      var row = tr(th(time).attr("scope", "row"));
      var current = sample.value().current();
      if (current.isPresent()) {
        var second = current.orElseThrow().value();
        row.children(
            td(Integer.toString(second.requests())),
            td(Integer.toString(second.errors())),
            td(MEAN.reading(second)),
            td(PEAK.reading(second)));
      } else {
        row.children(td("0"), td("0"), td("—"), td("—"));
      }
      plots.previous.ifPresent(p -> row.child(td(prior(p, sample.time()))));
      body.child(row.key(Long.toString(sample.time())));
    }
    return scroller("Checkout samples", table(thead(headers), body)).maxBlockSize(rem(20));
  }
}
