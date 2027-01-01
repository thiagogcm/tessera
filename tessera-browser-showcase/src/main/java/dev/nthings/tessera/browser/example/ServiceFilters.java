package dev.nthings.tessera.browser.example;

import static dev.nthings.tessera.browser.example.ServiceFeed.*;
import static dev.nthings.tessera.browser.example.ServiceStyle.*;
import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

import dev.nthings.tessera.browser.example.ServiceFeed.Checkout;
import dev.nthings.tessera.browser.visualization.FacetMenu;
import dev.nthings.tessera.browser.visualization.LiveSeries;
import dev.nthings.tessera.browser.visualization.TimeCursor;
import dev.nthings.tessera.core.AriaLive;
import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.Cursor;
import dev.nthings.tessera.css.TextAlign;
import dev.nthings.tessera.css.TrackList;
import dev.nthings.tessera.visualization.Bands.Band;
import dev.nthings.tessera.visualization.CrossFilter;
import dev.nthings.tessera.visualization.CrossFilter.Facet;
import dev.nthings.tessera.visualization.Distribution.Bucket;
import dev.nthings.tessera.visualization.RegularSeries;
import dev.nthings.tessera.visualization.SeriesReference;
import dev.nthings.tessera.visualization.SeriesView;
import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/// Shared selection for all views of a checkout. The raw rows stay on their original report.
final class ServiceFilters {
  private static final FacetMenu<Checkout, String> SERVICES_MENU =
      FacetMenu.of(CrossFilter.by(Checkout::service), SERVICES);
  private static final FacetMenu<Checkout, String> RESULTS_MENU =
      FacetMenu.of(CrossFilter.by(Checkout::result), RESULTS);
  private static final Facet<Checkout, Band> BAND = CrossFilter.by(ServiceDistribution::band);
  private static final FacetMenu<Checkout, Band> BANDS_MENU =
      new FacetMenu<>(
          BAND,
          ServiceDistribution.BANDS.intervals(),
          ServiceDistribution::key,
          ServiceDistribution::label);

  private final SeriesView<Report> view;
  private final TimeCursor cursor;
  private CrossFilter<Checkout> filter = new CrossFilter<>();

  private record Pin(Sample<Report> report, CrossFilter<Checkout> filter) {}

  private Optional<Pin> pin = Optional.empty();
  private @Nullable Interval cached;

  ServiceFilters(LiveSeries<Report> live) {
    view = live.view();
    cursor = live.cursor();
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
          filter.counts(SERVICES_MENU.facet(), rows),
          filter.counts(RESULTS_MENU.facet(), rows),
          filter.counts(BAND, rows));
    }
  }

  private static final class Interval {
    final RegularSeries<Report> source;
    final RegularSeries<Report> history;
    final CrossFilter<Checkout> filter;
    private @Nullable ServiceChart chart;
    final RegularSeries<Report> reports;
    private final Map<Report, Breakdown> parts = new IdentityHashMap<>();
    private @Nullable List<Checkout> selected;
    final long count;
    final long total;
    final Map<String, Long> services = new HashMap<>();
    final Map<String, Long> results = new HashMap<>();
    final Map<Band, Long> bands = new HashMap<>();

    Interval(
        RegularSeries<Report> source,
        RegularSeries<Report> history,
        CrossFilter<Checkout> filter,
        @Nullable Interval previous) {
      this.source = source;
      this.history = history;
      this.filter = filter;
      long size = 0;
      long matches = 0;
      for (var sample : source.series().samples()) {
        var report = sample.value();
        var part =
            previous == null || previous.filter != filter ? null : previous.parts.get(report);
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

    ServiceChart chart() {
      if (chart == null) {
        chart = new ServiceChart(reports, previous());
      }
      return chart;
    }

    Optional<SeriesReference<Report>> previous() {
      var earlier = history.previous(source.window());
      if (!filter.isFiltered()) {
        return earlier;
      }
      return earlier.map(prior ->
          new SeriesReference<>(
              prior.source().map(report -> matching(report, filter)), prior.window()));
    }

    private static <K> void add(Map<K, Long> totals, Map<K, Long> counts) {
      counts.forEach((key, count) -> totals.merge(key, count, Long::sum));
    }

    List<Checkout> matches() {
      if (selected == null) {
        selected =
            reports.series().samples().reversed().stream()
                .flatMap(s -> s.value().checkouts().stream())
                .toList();
      }
      return selected;
    }
  }

  private static Report matching(Report report, CrossFilter<Checkout> filter) {
    return filter.isFiltered() ? Report.summarize(filter.matches(report.checkouts())) : report;
  }

  private Interval interval() {
    var data = view.visible();
    var history = view.overview();
    if (cached == null
        || cached.source != data
        || cached.history != history
        || cached.filter != filter) {
      cached = new Interval(data, history, filter, cached);
    }
    return cached;
  }

  ServiceChart chart() {
    return interval().chart();
  }

  RegularSeries<Report> visible() {
    return interval().reports;
  }

  /// Every matching checkout in the range, newest second first. The same list until the range or
  /// the filters change.
  List<Checkout> matches() {
    return interval().matches();
  }

  private void change(CrossFilter<Checkout> next) {
    filter = next;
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

  static TagElement summary(RegularSeries<Report> series) {
    var range = new Interval(series, series, new CrossFilter<>(), null);
    var services = row().fontSize(px(14));
    for (String name : SERVICES) {
      services.child(span(name + " · " + range.services.getOrDefault(name, 0L)));
    }
    var results = row().fontSize(px(14)).textColor(DIM);
    for (String name : RESULTS) {
      results.child(span(name + " · " + range.results.getOrDefault(name, 0L)));
    }
    return box(div(strong("Checkouts by service and result")))
        .grid()
        .gap(px(8))
        .child(services)
        .child(results);
  }

  TagElement controls() {
    var range = interval();
    var menus =
        div(
                menu("Service", SERVICES_MENU, range.services),
                menu("Error category", RESULTS_MENU, range.results),
                menu("Latency band", BANDS_MENU, range.bands))
            .grid()
            .gridColumns(TrackList.autoFit(px(242)))
            .gap(px(12));
    // A native disabled button would drop keyboard focus once it has cleared the filters.
    var clear = control("Clear filters").ariaDisabled(!filter.isFiltered());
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
    return div(menus, row().child(status).child(clear.onClick(this::clear)))
        .role(Role.GROUP)
        .ariaLabel("Checkout filters")
        .grid()
        .gap(px(10));
  }

  private void clear() {
    if (filter.isFiltered()) {
      change(new CrossFilter<>());
    }
  }

  private <K> TagElement menu(String title, FacetMenu<Checkout, K> menu, Map<K, Long> counts) {
    var field =
        select()
            .fontInherit()
            .bg(PANEL)
            .textColor(INK)
            .border(Border.hairline(filter.selectionSize(menu.facet()) == 0 ? GRID : MINT))
            .rounded(px(8))
            .p(px(9))
            .minInlineSize(zero())
            .inlineSize(pct(100));
    return Elements.label(title)
        .child(menu.bind(field, "All", counts, () -> filter, this::change))
        .minInlineSize(zero())
        .grid()
        .gap(px(6))
        .fontSize(px(14))
        .textColor(DIM);
  }

  /// A range count, as a toggle that filters every view by its band.
  Content band(Bucket bucket, TagElement bar) {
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
    return toggle.onClick(() ->
        change(filter.selected(BAND, band) ? filter.without(BAND) : filter.where(BAND, band)));
  }

  void filterBand(Band band, long time) {
    change(filter.where(BAND, band));
    cursor.seek(time);
  }
}
