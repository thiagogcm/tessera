package dev.nthings.tessera.browser.example;

import static dev.nthings.tessera.browser.example.ServiceFeed.clock;
import static dev.nthings.tessera.browser.example.ServiceStyle.*;
import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveDialog;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.browser.example.ServiceFeed.Checkout;
import dev.nthings.tessera.browser.example.ServiceFeed.Report;
import dev.nthings.tessera.browser.visualization.LiveSeries;
import dev.nthings.tessera.browser.visualization.TimeCursor;
import dev.nthings.tessera.components.Modal;
import dev.nthings.tessera.core.AriaPopup;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.IntoElement;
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
  /// What the dialog shows: one second, optionally narrowed to a band. Without a `checkout` it
  /// starts at the slowest one.
  private record Inspection(Sample<Report> sample, @Nullable Band band, @Nullable String checkout) {

    List<Checkout> slowestFirst() {
      return sample.value().checkouts().stream()
          .filter(row -> band == null || band.contains(row.millis()))
          .sorted(Comparator.comparingLong(Checkout::millis).reversed())
          .toList();
    }
  }

  private final SeriesView<Report> view;
  private final TimeCursor cursor;
  private final ServiceFilters filters;
  private @Nullable Inspection inspection;

  ServiceInspector(LiveSeries<Report> live, ServiceFilters filters) {
    view = live.view();
    cursor = live.cursor();
    this.filters = filters;
  }

  /// Opens a whole second. Call inside a root update.
  void open(Sample<Report> report) {
    open(new Inspection(report, null, null));
  }

  private void open(Inspection next) {
    view.pause();
    inspection = next;
  }

  /// The `count` of requests in `bucket`, as a button that opens them unless there are none.
  IntoElement count(Bindings bind, Sample<Report> report, Bucket bucket, TagElement count) {
    if (bucket.count() == 0) {
      return count;
    }
    var name =
        "Inspect "
            + ServiceDistribution.label(bucket.band())
            + " at "
            + clock(report.time())
            + ", "
            + bucket.count()
            + (bucket.count() == 1 ? " request" : " requests");
    var button = linkButton(count).ariaLabel(name).blockSize(px(24)).inlineSize(pct(100));
    return trigger(bind, button, new Inspection(report, bucket.band(), null));
  }

  /// The ID of a `checkout` in `report`, as a button that opens it.
  IntoElement checkout(Bindings bind, Sample<Report> report, Checkout checkout) {
    var button = linkButton(text(checkout.id())).ariaLabel("Open checkout " + checkout.id());
    return trigger(bind, button, new Inspection(report, null, checkout.id()));
  }

  private IntoElement trigger(Bindings bind, TagElement button, Inspection target) {
    return bind.button(
        button.ariaHasPopup(AriaPopup.DIALOG),
        () -> {
          cursor.seek(target.sample().time());
          open(target);
        });
  }

  LiveContent dialog(BrowserRoot root, ElementRef fallback) {
    var current = inspection;
    return Live.compose(at -> {
      var modal = Modal.of("Checkout details").scopeId("checkout-detail");
      if (current != null) {
        modal.body(content(new Bindings(root, at), current));
      }
      return at.place(
          LiveDialog.of(modal)
              .bindOpen(current != null)
              .onDismiss(() -> inspection = null)
              .focusFallback(fallback));
    });
  }

  private TagElement content(Bindings bind, Inspection current) {
    var sample = current.sample();
    var report = sample.value();
    var band = current.band();
    var body =
        div(strong(ServiceChart.describe(sample)))
            .grid()
            .gridColumns(TrackList.of(GridTrack.flexible()))
            .gap(px(12));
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
              bind,
              LiveElement.of(menu(bands))
                  .bindValue(band == null ? "" : ServiceDistribution.key(band))
                  .onValueChange(value ->
                      inspection =
                          new Inspection(
                              sample,
                              value.isEmpty()
                                  ? null
                                  : ServiceDistribution.BANDS.bandOf(Long.parseLong(value)),
                              null))));
      var matches = current.slowestFirst();
      var checkout =
          matches.stream()
              .filter(row -> row.id().equals(current.checkout()))
              .findFirst()
              .orElse(matches.getFirst());
      var requests = select();
      for (var row : matches) {
        requests.child(option(row.id(), row.id() + " · " + row.millis() + " ms"));
      }
      body.child(
          field(
              "Checkout, slowest first",
              bind,
              LiveElement.of(menu(requests))
                  .bindValue(checkout.id())
                  .onValueChange(value -> inspection = new Inspection(sample, band, value))));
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
    long time = sample.time();
    if (time > window.start() && time < window.end()) {
      actions.child(
          action(
              bind,
              "Set start here",
              () -> view.navigate(view.viewport().brush(time, window.end()))));
      actions.child(
          action(
              bind,
              "Set end here",
              () -> view.navigate(view.viewport().brush(window.start(), time))));
    }
    if (report.hasMatches()) {
      actions.child(action(bind, "Pin second", () -> filters.pin(sample)));
    }
    if (band != null && window.contains(time)) {
      actions.child(
          action(
              bind,
              "Filter charts by " + ServiceDistribution.label(band),
              () -> filters.filterBand(band, time)));
    }
    return body.child(actions);
  }

  private static TagElement menu(TagElement select) {
    return select.inlineSize(pct(100)).minInlineSize(zero()).p(px(8)).fontInherit();
  }

  private static TagElement field(String name, Bindings bind, LiveElement select) {
    return label(name).child(bind.place(select)).grid().gap(px(4)).minInlineSize(zero());
  }

  /// Applies `run` to the monitor and closes the dialog.
  private IntoElement action(Bindings bind, String title, Runnable run) {
    return bind.button(
        control(title),
        () -> {
          run.run();
          inspection = null;
        });
  }
}
