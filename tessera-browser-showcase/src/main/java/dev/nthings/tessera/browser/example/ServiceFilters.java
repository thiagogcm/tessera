package dev.nthings.tessera.browser.example;

import static dev.nthings.tessera.browser.example.ServiceChart.*;
import static dev.nthings.tessera.browser.example.ServiceDemo.control;
import static dev.nthings.tessera.browser.example.ServiceFeed.*;
import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.browser.TimeCursor;
import dev.nthings.tessera.browser.example.ServiceFeed.Checkout;
import dev.nthings.tessera.core.AriaLive;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.Placer;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.Cursor;
import dev.nthings.tessera.css.Overflow;
import dev.nthings.tessera.css.TextAlign;
import dev.nthings.tessera.css.TrackList;
import dev.nthings.tessera.visualization.Bands.Band;
import dev.nthings.tessera.visualization.CrossFilter;
import dev.nthings.tessera.visualization.CrossFilter.Facet;
import dev.nthings.tessera.visualization.Distribution.Bucket;
import dev.nthings.tessera.visualization.SeriesReference;
import dev.nthings.tessera.visualization.SeriesView;
import dev.nthings.tessera.visualization.TimeSeries;
import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/// Shared selection for all views of a checkout. The raw rows stay on their original report.
final class ServiceFilters {
  private static final Facet<Checkout, String> SERVICE = CrossFilter.by(Checkout::service);
  private static final Facet<Checkout, String> RESULT = CrossFilter.by(Checkout::result);
  private static final Facet<Checkout, Band> BAND = CrossFilter.by(ServiceDistribution::band);
  private static final int PAGE_SIZE = 12;

  private final SeriesView<Report> view;
  private final TimeCursor cursor;
  private CrossFilter<Checkout> filter = new CrossFilter<>();

  private record Pin(Sample<Report> report, CrossFilter<Checkout> filter) {}

  private Optional<Pin> pin = Optional.empty();
  private @Nullable Interval cached;
  private boolean expanded;
  private int page;

  ServiceFilters(SeriesView<Report> view, TimeCursor cursor) {
    this.view = view;
    this.cursor = cursor;
  }

  // The feed reuses immutable reports across snapshots. A late correction supplies a new report,
  // even at the same second. Counts must include the alternatives under the other active facets.
  private record Breakdown(
      Report selection,
      Map<String, Long> services,
      Map<String, Long> results,
      Map<Band, Long> bands) {
    static Breakdown of(Report report, CrossFilter<Checkout> filter) {
      var rows = report.checkouts();
      return new Breakdown(
          matching(report, filter),
          filter.counts(SERVICE, rows),
          filter.counts(RESULT, rows),
          filter.counts(BAND, rows));
    }
  }

  private static final class Interval {
    final TimeSeries<Report> source;
    final TimeSeries<Report> reports;
    private final Map<Report, Breakdown> parts = new IdentityHashMap<>();
    private @Nullable List<Checkout> selected;
    final long count;
    final long total;
    final Map<String, Long> services = new HashMap<>();
    final Map<String, Long> results = new HashMap<>();
    final Map<Band, Long> bands = new HashMap<>();

    Interval(TimeSeries<Report> source, CrossFilter<Checkout> filter, @Nullable Interval previous) {
      this.source = source;
      long size = 0;
      long matches = 0;
      for (var sample : source.samples()) {
        var report = sample.value();
        var part = previous == null ? null : previous.parts.get(report);
        if (part == null) {
          part = Breakdown.of(report, filter);
        }
        parts.put(report, part);
        size += report.requests();
        matches += part.selection().requests();
        add(services, part.services());
        add(results, part.results());
        add(bands, part.bands());
      }
      total = size;
      count = matches;
      reports =
          filter.isFiltered()
              ? source.map(report -> Objects.requireNonNull(parts.get(report)).selection())
              : source;
    }

    private static <K> void add(Map<K, Long> totals, Map<K, Long> counts) {
      counts.forEach((key, count) -> totals.merge(key, count, Long::sum));
    }

    List<Checkout> matches() {
      if (selected == null) {
        selected =
            reports.samples().reversed().stream()
                .flatMap(s -> s.value().checkouts().stream())
                .toList();
      }
      return selected;
    }
  }

  private static Report matching(Report report, CrossFilter<Checkout> filter) {
    return filter.isFiltered() ? Report.summarize(filter.matches(report.checkouts())) : report;
  }

  Optional<SeriesReference<Report>> previous() {
    var earlier = view.overview().previous(view.viewport().window());
    if (!filter.isFiltered()) {
      return earlier;
    }
    return earlier.map(prior ->
        new SeriesReference<>(
            prior.source().map(report -> matching(report, filter)), prior.window()));
  }

  private Interval interval() {
    var data = view.visible().series();
    if (cached == null || cached.source != data) {
      cached = new Interval(data, filter, cached);
      page = 0;
    }
    return cached;
  }

  TimeSeries<Report> visible() {
    return interval().reports;
  }

  private void change(CrossFilter<Checkout> next) {
    filter = next;
    cached = null;
    view.pause();
    cursor.clear();
  }

  void pin(Sample<Report> sample) {
    if (sample.value().hasMatches()) {
      view.pause();
      pin = Optional.of(new Pin(sample, filter));
    }
  }

  Optional<Sample<Report>> pinned() {
    return pin.map(Pin::report);
  }

  void unpin() {
    pin = Optional.empty();
  }

  boolean sameFilters() {
    return pin.map(saved -> saved.filter().equals(filter)).orElse(false);
  }

  void restorePin() {
    change(pin.orElseThrow().filter());
  }

  void collapse() {
    expanded = false;
  }

  static TagElement summary(TimeSeries<Report> series) {
    var range = new Interval(series, new CrossFilter<>(), null);
    var services = row().fontSize(px(14));
    for (String name : SERVICES) {
      services.child(span(name + " · " + range.services.getOrDefault(name, 0L)));
    }
    var results = row().fontSize(px(14)).textColor(DIM);
    for (String name : RESULTS) {
      results.child(span(name + " · " + range.results.getOrDefault(name, 0L)));
    }
    return box(strong("Checkouts by service and result"))
        .grid()
        .gap(px(8))
        .child(services)
        .child(results);
  }

  TagElement controls(
      Placer<LiveContent> at, BiFunction<TagElement, Runnable, IntoElement> action) {
    var range = interval();
    var menus =
        div(
                menu(
                    at,
                    "Service",
                    SERVICE,
                    SERVICES,
                    range.services,
                    Function.identity(),
                    Function.identity()),
                menu(
                    at,
                    "Error category",
                    RESULT,
                    RESULTS,
                    range.results,
                    Function.identity(),
                    Function.identity()),
                menu(
                    at,
                    "Latency band",
                    BAND,
                    ServiceDistribution.BANDS.intervals(),
                    range.bands,
                    ServiceDistribution::key,
                    ServiceDistribution::label))
            .grid()
            .gridColumns(TrackList.autoFit(px(242)))
            .gap(px(12));
    var clear = control("Clear filters", false);
    if (!filter.isFiltered()) {
      clear.boolAttr("disabled").opacity(.5).cursor(Cursor.DEFAULT);
    }
    var count =
        range.total == 0
            ? "No reported checkouts"
            : range.count == 0
                ? "No checkouts match · " + range.total + " in range"
                : range.count + " of " + range.total + " checkouts";
    var status =
        strong(count)
            .ariaLive(view.following() ? AriaLive.OFF : AriaLive.POLITE)
            .textColor(range.count == 0 ? GOLD : INK);
    return div(
            menus,
            row().child(status).child(action.apply(clear, () -> change(new CrossFilter<>()))))
        .role(Role.GROUP)
        .ariaLabel("Checkout filters")
        .grid()
        .gap(px(10));
  }

  private <K> TagElement menu(
      Placer<LiveContent> at,
      String title,
      Facet<Checkout, K> facet,
      List<K> options,
      Map<K, Long> counts,
      Function<K, String> encode,
      Function<K, String> label) {
    long all = counts.values().stream().mapToLong(Long::longValue).sum();
    var choices = select(option("", "All · " + all));
    String value = "";
    for (var key : options) {
      choices.child(
          option(encode.apply(key), label.apply(key) + " · " + counts.getOrDefault(key, 0L)));
      if (filter.selected(facet, key)) {
        value = encode.apply(key);
      }
    }
    var field =
        choices
            .fontInherit()
            .bg(PANEL)
            .textColor(INK)
            .border(Border.hairline(value.isEmpty() ? GRID : MINT))
            .rounded(px(8))
            .p(px(9))
            .minInlineSize(zero())
            .inlineSize(pct(100));
    return Elements.label(title)
        .child(
            at.place(
                LiveElement.of(field)
                    .bindValue(value)
                    .onValueChange(key ->
                        change(
                            key.isEmpty()
                                ? filter.without(facet)
                                : filter.where(
                                    facet,
                                    options.stream()
                                        .filter(k -> encode.apply(k).equals(key))
                                        .findFirst()
                                        .orElseThrow())))))
        .minInlineSize(zero())
        .grid()
        .gap(px(6))
        .fontSize(px(14))
        .textColor(DIM);
  }

  IntoElement band(
      Bucket bucket, TagElement bar, BiFunction<TagElement, Runnable, IntoElement> action) {
    var band = bucket.band();
    var name = ServiceDistribution.label(band);
    boolean selected = filter.selected(BAND, band);
    var options = interval().bands;
    long available =
        selected
            ? options.values().stream().mapToLong(Long::longValue).sum()
            : options.getOrDefault(band, 0L);
    var toggle =
        button(bar)
            .attr("type", "button")
            .ariaPressed(selected)
            .ariaLabel(
                "Filter "
                    + name
                    + ", "
                    + bucket.count()
                    + " selected. "
                    + (selected ? "Clear band to show " : "Show ")
                    + available
                    + " requests")
            .blockSize(px(24))
            .cursor(Cursor.POINTER)
            .fontInherit()
            .fontWeight(selected ? 800 : 400)
            .bg(PANEL)
            .textAlign(TextAlign.END)
            .inlineSize(pct(100))
            .p(zero())
            .rounded(px(3))
            .border(Border.hairline(selected ? MINT : GRID));
    if (selected) {
      toggle.underline();
    }
    return action.apply(
        toggle,
        () ->
            change(filter.selected(BAND, band) ? filter.without(BAND) : filter.where(BAND, band)));
  }

  void filterBand(Band band, long time) {
    change(filter.where(BAND, band));
    cursor.seek(time);
  }

  private static TagElement heading(String title) {
    return th(title).attr("scope", "col").textAlign(TextAlign.START).py(px(6));
  }

  TagElement checkouts(
      BiFunction<TagElement, Runnable, IntoElement> action,
      Function<Checkout, IntoElement> inspect) {
    var toggle =
        control(expanded ? "Hide checkouts" : "View checkouts", false).ariaExpanded(expanded);
    var header =
        row()
            .child(
                action.apply(
                    toggle,
                    () -> {
                      expanded = !expanded;
                      if (expanded) {
                        view.pause();
                        page = 0;
                      }
                    }));
    var panel = div(header).grid().gap(px(8)).minInlineSize(zero());
    if (!expanded) {
      return panel;
    }
    var rows = interval().matches();
    if (rows.isEmpty()) {
      return panel.child(small("No checkouts to display.").textColor(DIM));
    }
    int start = page * PAGE_SIZE;
    int end = Math.min(start + PAGE_SIZE, rows.size());
    var previous = control("Previous", false);
    var next = control("Next", false);
    if (start == 0) {
      previous.boolAttr("disabled").opacity(.5);
    }
    if (end == rows.size()) {
      next.boolAttr("disabled").opacity(.5);
    }
    header.child(
        row()
            .child(action.apply(previous, () -> page = Math.max(0, page - 1)))
            .child(small((start + 1) + "–" + end + " of " + rows.size()).ariaLive(AriaLive.POLITE))
            .child(
                action.apply(
                    next, () -> page = Math.min(page + 1, (rows.size() - 1) / PAGE_SIZE))));
    var body = tbody();
    for (var checkout : rows.subList(start, end)) {
      body.child(
          tr(
                  th(inspect.apply(checkout))
                      .attr("scope", "row")
                      .textAlign(TextAlign.START)
                      .py(px(3)),
                  td(clock(checkout.second())),
                  td(checkout.service()),
                  td(checkout.result()),
                  td(checkout.millis() + " ms"))
              .key(checkout.id()));
    }
    return panel.child(
        div(table(
                    caption("Matching checkouts, newest second first").textAlign(TextAlign.START),
                    thead(
                        tr(
                            heading("Checkout"),
                            heading("Time"),
                            heading("Service"),
                            heading("Result"),
                            heading("Latency"))),
                    body)
                .inlineSize(pct(100))
                .minInlineSize(px(525))
                .textAlign(TextAlign.START)
                .fontSize(px(14)))
            .minInlineSize(zero())
            .overflowX(Overflow.AUTO)
            .tabIndex(0));
  }
}
