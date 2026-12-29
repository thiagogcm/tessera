package dev.nthings.tessera.browser.example;

import static dev.nthings.tessera.browser.example.ServiceFeed.clock;
import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveDialog;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.browser.TimeCursor;
import dev.nthings.tessera.browser.example.ServiceFeed.Checkout;
import dev.nthings.tessera.browser.example.ServiceFeed.Report;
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
import dev.nthings.tessera.visualization.Distribution.Bucket;
import dev.nthings.tessera.visualization.SeriesView;
import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.util.Comparator;
import org.jspecify.annotations.Nullable;

/// A single native dialog for a reported second, a heatmap cell or a specific checkout. Browsing
/// the second is local until the reader explicitly applies a filter, range or pin.
final class ServiceInspector {
  private final SeriesView<Report> view;
  private final ServiceFilters filters;
  private final TimeCursor cursor;
  private @Nullable Sample<Report> sample;
  private String band = "";
  private String id = "";

  ServiceInspector(SeriesView<Report> view, ServiceFilters filters, TimeCursor cursor) {
    this.view = view;
    this.filters = filters;
    this.cursor = cursor;
  }

  LiveElement trigger(
      BrowserRoot root, TagElement button, Sample<Report> report, String bucket, String checkout) {
    return LiveElement.of(button.ariaHasPopup(AriaPopup.DIALOG))
        .onClick(
            root.update(() -> {
              view.pause();
              cursor.seek(report.time());
              sample = report;
              band = bucket;
              id = checkout;
            }));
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
              .onDismiss(() -> sample = null)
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
    if (report.hasMatches()) {
      var bands = select(option("", "All · " + report.requests()));
      for (Bucket bucket : ServiceDistribution.buckets(report)) {
        if (bucket.count() > 0) {
          String name = bucket.label() + " ms";
          bands.child(option(name, name + " · " + bucket.count()));
        }
      }
      body.child(
          field(
              "Band in this second",
              at,
              LiveElement.of(menu(bands))
                  .bindValue(band)
                  .onValueChange(value -> {
                    band = value;
                    id = "";
                  })));
      var matches =
          report.checkouts().stream()
              .filter(r -> band.isEmpty() || ServiceDistribution.band(r).equals(band))
              .sorted(Comparator.comparingLong(Checkout::millis).reversed())
              .toList();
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
    if (!band.isEmpty()) {
      actions.child(
          action(at, root, "Filter charts by " + band, () -> filters.filterBand(band, time)));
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
