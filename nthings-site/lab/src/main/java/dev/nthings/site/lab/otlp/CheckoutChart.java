package dev.nthings.site.lab.otlp;

import static dev.nthings.site.lab.BenchFrame.*;
import static dev.nthings.site.lab.otlp.CheckoutPlots.*;
import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

import dev.nthings.site.design.Look;
import dev.nthings.site.lab.otlp.CheckoutHistory.Filter;
import dev.nthings.site.lab.otlp.CheckoutHistory.Order;
import dev.nthings.tessera.browser.*;
import dev.nthings.tessera.browser.SharedView.Controls;
import dev.nthings.tessera.browser.visualization.LiveSeries;
import dev.nthings.tessera.browser.visualization.SeriesOverview;
import dev.nthings.tessera.browser.visualization.TimeCursor;
import dev.nthings.tessera.components.TableColumn;
import dev.nthings.tessera.components.TableColumns;
import dev.nthings.tessera.components.TableGrid;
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
  private final SeriesOverview<CheckoutHistory> overview;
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
  private boolean tableOpen;
  private @Nullable SampleTable cachedTable;

  private record SampleTable(CheckoutPlots plots, Optional<Long> position, LiveContent content) {}

  CheckoutChart(Station station, LongSupplier clock, Consumer<Journey> inspect) {
    this.station = station;
    this.inspect = inspect;
    live = new LiveSeries<>(() -> station.checkouts(clock.getAsLong()));
    view = live.view();
    cursor = live.cursor();
    plots = new CheckoutPlots(view, filter);
    overview =
        new SeriesOverview<>(
            view, 15, Look.SIGNAL_LINE, CheckoutPlots::clock, CheckoutPlots::overview);
  }

  private void toggle() {
    live.toggle();
    if (view.following()) {
      station.resume();
      tableOpen = false;
      cachedTable = null;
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

  IntoElement returnLink(Controls wiring) {
    if (pinned.isEmpty()) return fragment();
    return wiring.bind(
        () -> fragment(),
        root ->
            LiveElement.of(choice("Back to checkout history"))
                .onClick(() -> {
                  var target =
                      root.services()
                          .element(
                              view.following() || plots.readings.samples().isEmpty()
                                  ? panel
                                  : origin);
                  target.focus();
                  target.scrollIntoView();
                }));
  }

  private static TagElement row() {
    return div().flex().flexWrap().itemsCenter().gap(rem(.5)).justifyBetween();
  }

  IntoElement markup(Controls wiring, String selected) {
    var data = view.visible().series();
    if (plots.source != data || !plots.filter.equals(filter)) {
      if (!plots.data.window().equals(data.window()) && !view.following()) cursor.clear();
      plots = new CheckoutPlots(view, filter);
      notice = "";
    }
    pinned = pinned.filter(p -> p.value().id().equals(selected));
    if (!view.following()) freeze();
    var title = row().child(h3("Checkout history"));
    title.child(interactive(wiring, () -> actions(wiring)));
    var current = cursor.current(plots.readings);
    var chart =
        section(
                title,
                interactive(wiring, () -> filters(wiring)),
                wiring.bind(
                    () -> totals("Recorded"),
                    _ -> LiveContent.of(totals(view.following() ? "Live" : "Paused"))))
            .id(panel)
            .tabIndex(-1)
            .ariaLabel("Checkout history")
            .attr("class", "history")
            .mt(rem(2))
            .minInlineSize(zero());
    chart.child(
        interactive(
            wiring,
            () -> small(plots.comparison).block().tabularNums().textColor(Tokens.TEXT_MUTED)));
    chart.child(
        small(current.map(plots::describe).orElse("No matching checkouts in this interval"))
            .block()
            .tabularNums()
            .mt(rem(.5)));
    chart.child(wiring.bind(() -> charts(null), root -> liveCharts(root, div())));
    chart.child(
        small(
                "UTC · Dashed rule at 1 s · Red ticks mark errors"
                    + (plots.previous.isPresent()
                        ? " · Dotted lines show the preceding period"
                        : ""))
            .textColor(Tokens.TEXT_MUTED));
    chart.child(
        wiring.bind(
            () -> details(summary("Checkout samples"), samples(null)),
            _ -> LiveContent.of(explore(wiring))));
    return chart;
  }

  private IntoElement actions(Controls wiring) {
    var peak = plots.peak;
    var open = choice("Open slowest checkout");
    if (peak.isEmpty()) open.boolAttr("disabled");
    return row()
        .child(
            wiring.button(
                choice(view.following() ? "Pause history" : "Follow latest"), this::toggle))
        .child(
            wiring.button(
                open,
                () ->
                    peak.ifPresent(sample -> {
                      origin = latency;
                      open(sample.time(), new Sample<>(sample.time(), sample.value().slowest()));
                    })));
  }

  private IntoElement totals(String mode) {
    return small(mode + " · " + plots.totals + " · before sampling")
        .block()
        .mt(rem(.75))
        .tabularNums();
  }

  private IntoElement explore(Controls wiring) {
    var controls = fragment();
    controls.child(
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
                      else cachedTable = null;
                    })));
    if (!view.following()) {
      cursor.position(plots.readings).ifPresent(sample -> controls.child(matches(wiring, sample)));
    }
    if (pinned.isPresent() && pinned.flatMap(plots::position).isEmpty()) {
      controls.child(
          small(
                  "Pinned checkout at "
                      + clock(pinned.orElseThrow().time())
                      + " UTC is outside the displayed results.")
              .block());
    }
    controls.child(small(notice).role(Role.STATUS).block());
    if (tableOpen) {
      controls.child(
          small(
                  "Use Up and Down to move between rows, Home and End to jump and Enter to open a trace.")
              .textColor(Tokens.TEXT_MUTED));
      controls.child(wiring.bind(() -> fragment(), root -> sampleTable(root, div())));
    }
    return controls;
  }

  private LiveContent liveCharts(BrowserRoot root, TagElement host) {
    var controls = overview.controls(root);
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
                                origin =
                                    root.services().element(traffic).focused() ? traffic : latency;
                                open(sample);
                              })
                          .tooltip((hint, sample) ->
                              hint.text(plots.describe(sample))
                                  .tabularNums()
                                  .maxInlineSize(CssLength.min(dvw(85), rem(23))));
                  return div(
                      div(at.place(overview)).fontSize(px(11)).mt(rem(.75)),
                      div(at.place(controls.endpoints("From UTC", "To UTC")))
                          .fontSize(rem(.875))
                          .accentColor(Look.SIGNAL_LINE),
                      row()
                          .mt(rem(.5))
                          .role(Role.GROUP)
                          .ariaLabel("Checkout range controls")
                          .children(
                              row()
                                  .children(
                                      at.place(
                                          controls.preset(
                                              choice("15 seconds"),
                                              15,
                                              range ->
                                                  pinned
                                                      .flatMap(plots::position)
                                                      .orElse(range.window().end()))),
                                      at.place(controls.preset(choice("Full minute"), 60))),
                              row()
                                  .children(
                                      at.place(controls.panBuckets(choice("Earlier 5 s"), -5)),
                                      at.place(controls.panBuckets(choice("Later 5 s"), 5)))),
                      small("Drag to compare a range, or tap to center it.")
                          .textColor(Tokens.TEXT_MUTED),
                      charts(binding));
                }));
    return content.child(
        live.watch("checkout-clock", panel, Duration.ofSeconds(1), overview::dragging));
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

  private IntoElement filters(Controls wiring) {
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
                wiring.input(
                    dependencies.ariaLabel("Slowest downstream service"),
                    filter.service(),
                    value -> filter(new Filter(value, filter.outcome(), filter.band())))))
        .child(
            field(
                "Outcome",
                wiring.input(
                    results.ariaLabel("Outcome"),
                    filter.outcome(),
                    value -> filter(new Filter(filter.service(), value, filter.band())))))
        .child(
            field(
                "Latency",
                wiring.input(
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

  private IntoElement matches(Controls wiring, Sample<Aligned<CheckoutHistory>> sample) {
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
                wiring.input(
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
    var position = cursor.position(plots.readings).map(Sample::time);
    if (cachedTable != null
        && cachedTable.plots == plots
        && cachedTable.position.equals(position)) {
      return cachedTable.content;
    }
    var buttons = cursor.rows(root);
    var content =
        LiveElement.of(host)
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
                      if (position.orElseThrow() == time) button.ariaCurrent(AriaCurrent.TRUE);
                      return at.place(
                          buttons.button(
                              time,
                              button,
                              () -> {
                                origin = latency;
                                open(sample);
                              }));
                    })));
    cachedTable = new SampleTable(plots, position, content);
    return content;
  }

  /// Register the row buttons in the same newest-first order as the time cursor. Empty intervals in
  /// this period can still point at an actual checkout in the previous one.
  private record Second(Sample<Aligned<CheckoutHistory>> sample) {
    String key() {
      return Long.toString(sample.time());
    }

    Optional<CheckoutHistory> report() {
      return sample.value().current().map(Sample::value);
    }

    int requests() {
      return report().map(CheckoutHistory::requests).orElse(0);
    }

    int errors() {
      return report().map(CheckoutHistory::errors).orElse(0);
    }
  }

  private IntoElement samples(
      java.util.function.@Nullable Function<Sample<Aligned<CheckoutHistory>>, IntoElement>
          control) {
    var utc =
        TableColumn.of("UTC", Second::sample)
            .width(rem(7))
            .rowHeader()
            .render(sample ->
                control == null ? span(clock(sample.time())).tabularNums() : control.apply(sample));
    var counts =
        TableColumn.of("Checkouts", Second::requests)
            .align(TableGrid.Align.NUMERIC)
            .width(rem(6))
            .render(count -> span(count.toString()));
    var errors =
        TableColumn.of("Errors", Second::errors)
            .align(TableGrid.Align.NUMERIC)
            .width(rem(4.5))
            .styles((count, cell) -> {
              if (count > 0) cell.textColor(Tokens.STATUS_DANGER_TEXT).fontWeight(700);
            });
    var mean =
        TableColumn.of("Mean", Second::report)
            .align(TableGrid.Align.NUMERIC)
            .width(rem(6))
            .format(value -> value.map(MEAN::reading).orElse("—"));
    var peak =
        TableColumn.of("Peak", Second::report)
            .align(TableGrid.Align.NUMERIC)
            .width(rem(6))
            .format(value -> value.map(PEAK::reading).orElse("—"))
            .styles((value, cell) -> {
              if (value.isPresent() && value.get().peakMillis() >= Settings.SLOW.toMillis()) {
                cell.bg(Look.SIGNAL).textColor(Look.SIGNAL_INK).fontWeight(700);
              }
            });
    var columns =
        plots
            .previous
            .map(period ->
                TableColumns.of(
                    Second::key,
                    utc,
                    counts,
                    errors,
                    mean,
                    peak,
                    TableColumn.of("Previous period", Second::sample)
                        .format(s -> prior(period, s.time()))))
            .orElseGet(() -> TableColumns.of(Second::key, utc, counts, errors, mean, peak));
    var seconds = plots.readings.samples().reversed().stream().map(Second::new).toList();
    return columns
        .table("samples", "Checkout samples", seconds)
        .tableLayout(TableLayout.FIXED)
        .stickyHead()
        .stackBelow(rem(plots.previous.isPresent() ? 48 : 32))
        .scopeStyles(s ->
            s.root(root -> root.maxBlockSize(rem(24)).fontSize(rem(.875)))
                .select(
                    ":scope table :is(thead, tbody) tr :is(th, td)",
                    cell -> cell.px(rem(.5)).py(rem(.375)))
                .select(":scope button", b -> b.styles(Look.button()).tabularNums().p(rem(.375)))
                .select(":scope button[aria-current]", Look.lit()));
  }
}
