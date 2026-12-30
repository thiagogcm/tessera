package dev.nthings.tessera.browser.example;

import static dev.nthings.tessera.browser.example.ServiceFeed.clock;
import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveDialog;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.browser.example.ServiceFeed.Checkout;
import dev.nthings.tessera.browser.example.ServiceFeed.Report;
import dev.nthings.tessera.browser.visualization.TimeCursor;
import dev.nthings.tessera.components.Modal;
import dev.nthings.tessera.core.AriaPopup;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.Placer;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.GridTrack;
import dev.nthings.tessera.css.TrackList;
import dev.nthings.tessera.visualization.Bands.Band;
import dev.nthings.tessera.visualization.Distribution.Bucket;
import dev.nthings.tessera.visualization.SeriesView;
import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.util.Comparator;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// A single native dialog for a reported second, a heatmap cell or a specific checkout. Browsing
/// the second is local until the reader explicitly applies a filter, range or pin.
final class ServiceInspector {
  private final SeriesView<Report> view;
  private final ServiceFilters filters;
  private final TimeCursor cursor;
  private @Nullable Sample<Report> sample;
  private @Nullable Band band;
  private List<Checkout> sorted = List.of();
  private @Nullable String id;

  ServiceInspector(SeriesView<Report> view, ServiceFilters filters, TimeCursor cursor) {
    this.view = view;
    this.filters = filters;
    this.cursor = cursor;
  }

  LiveElement trigger(
      BrowserRoot root,
      TagElement button,
      Sample<Report> report,
      @Nullable Band bucket,
      @Nullable String checkout) {
    return LiveElement.of(button.ariaHasPopup(AriaPopup.DIALOG))
        .onClick(
            root.update(() -> {
              cursor.seek(report.time());
              open(report, bucket, checkout);
            }));
  }

  void open(Sample<Report> report, @Nullable Band bucket, @Nullable String checkout) {
    view.pause();
    sample = report;
    sorted =
        report.value().checkouts().stream()
            .sorted(Comparator.comparingLong(Checkout::millis).reversed())
            .toList();
    band = bucket;
    id = checkout;
  }

  LiveContent dialog(BrowserRoot root, ElementRef fallback) {
    var selected = sample;
    return Live.compose(at -> {
      var modal = Modal.of("Checkout details").scopeId("checkout-detail");
      if (selected != null) {
        modal.body(content(at, root, selected));
      }
      return at.place(
          LiveDialog.of(modal)
              .bindOpen(selected != null)
              .onDismiss(() -> {
                sample = null;
                sorted = List.of();
              })
              .focusFallback(fallback));
    });
  }

  private TagElement content(Placer<LiveContent> at, BrowserRoot root, Sample<Report> selected) {
    var report = selected.value();
    var body =
        div(strong(ServiceChart.describe(selected)))
            .grid()
            .gridColumns(TrackList.of(GridTrack.flexible()))
            .gap(px(12));
    var current = band;
    if (report.hasMatches()) {
      var bands = select(option("", "All · " + report.requests()));
      for (Bucket bucket : ServiceDistribution.buckets(report)) {
        if (bucket.count() > 0) {
          bands.child(
              option(
                  ServiceDistribution.key(bucket.band()),
                  ServiceDistribution.label(bucket.band()) + " · " + bucket.count()));
        }
      }
      body.child(
          field(
              "Band in this second",
              at,
              LiveElement.of(menu(bands))
                  .bindValue(current == null ? "" : ServiceDistribution.key(current))
                  .onValueChange(value -> {
                    band =
                        value.isEmpty()
                            ? null
                            : ServiceDistribution.BANDS.bandOf(Long.parseLong(value));
                    id = null;
                  })));
      var matches =
          current == null
              ? sorted
              : sorted.stream().filter(r -> current.contains(r.millis())).toList();
      var checkout =
          matches.stream().filter(r -> r.id().equals(id)).findFirst().orElse(matches.getFirst());
      var requests = select();
      for (var row : matches) {
        requests.child(option(row.id(), row.id() + " · " + row.millis() + " ms"));
      }
      body.child(
          field(
              "Checkout, slowest first",
              at,
              LiveElement.of(menu(requests))
                  .bindValue(checkout.id())
                  .onValueChange(value -> id = value)));
      body.child(
          p(checkout.id()
                  + " · "
                  + clock(checkout.second())
                  + " · "
                  + checkout.service()
                  + " · "
                  + checkout.result()
                  + " · "
                  + checkout.millis()
                  + " ms")
              .role(Role.STATUS)
              .m(zero()));
    }
    var actions = div().flex().flexWrap().gap(px(8));
    var window = view.viewport().window();
    long time = selected.time();
    if (time > window.start() && time < window.end()) {
      actions.child(
          action(
              at,
              root,
              "Set start here",
              () -> view.navigate(view.viewport().brush(time, window.end()))));
      actions.child(
          action(
              at,
              root,
              "Set end here",
              () -> view.navigate(view.viewport().brush(window.start(), time))));
    }
    if (report.hasMatches()) {
      actions.child(action(at, root, "Pin second", () -> filters.pin(selected)));
    }
    if (current != null && window.contains(time)) {
      actions.child(
          action(
              at,
              root,
              "Filter charts by " + ServiceDistribution.label(current),
              () -> filters.filterBand(current, time)));
    }
    return body.child(actions);
  }

  private static TagElement menu(TagElement select) {
    return select.inlineSize(pct(100)).minInlineSize(zero()).p(px(8)).fontInherit();
  }

  private static TagElement field(String name, Placer<LiveContent> at, LiveElement select) {
    return Elements.label(name).child(at.place(select)).grid().gap(px(4)).minInlineSize(zero());
  }

  private IntoElement action(Placer<LiveContent> at, BrowserRoot root, String title, Runnable run) {
    return at.place(
        LiveElement.of(ServiceDemo.control(title, false))
            .onClick(
                root.update(() -> {
                  run.run();
                  sample = null;
                })));
  }
}
