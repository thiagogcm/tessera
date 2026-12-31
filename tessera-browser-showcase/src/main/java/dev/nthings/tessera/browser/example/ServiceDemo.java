package dev.nthings.tessera.browser.example;

import static dev.nthings.tessera.browser.example.ServiceChart.card;
import static dev.nthings.tessera.browser.example.ServiceFeed.clock;
import static dev.nthings.tessera.browser.example.ServiceStyle.*;
import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveContext;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.browser.example.ServiceFeed.Report;
import dev.nthings.tessera.browser.visualization.LiveSeries;
import dev.nthings.tessera.browser.visualization.SeriesOverview;
import dev.nthings.tessera.browser.visualization.TimeControls;
import dev.nthings.tessera.browser.visualization.TimeCursor;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.FontStack;
import dev.nthings.tessera.css.GridTrack;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.TrackList;
import dev.nthings.tessera.visualization.PlotFrame;
import dev.nthings.tessera.visualization.RegularSeries;
import dev.nthings.tessera.visualization.SeriesView;
import dev.nthings.tessera.visualization.TimeSeries.Aligned;
import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.time.Duration;
import java.util.Optional;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/// A live minute, two synchronized plots and an inspector that survives the rolling horizon.
final class ServiceDemo {
  private final LiveSeries<Report> live = new LiveSeries<>(new ServiceFeed()::read);
  private final SeriesView<Report> view = live.view();
  private final TimeCursor cursor = live.cursor();
  private final ServiceFilters filters = new ServiceFilters(live);
  private final SeriesOverview<Report> overview =
      new SeriesOverview<>(view, 15, MINT, ServiceFeed::clock, ServiceChart::overview);
  private final ElementRef panel = ElementRef.scoped("charts");
  private final ElementRef latency = ElementRef.scoped("latency");
  private final ElementRef requests = ElementRef.scoped("requests");
  private final ElementRef density = ElementRef.scoped("request-latencies");
  private final ServiceInspector inspector = new ServiceInspector(live, filters);
  private final ServiceCheckouts checkouts = new ServiceCheckouts(view, filters, inspector);
  private final ServiceSamples samples = new ServiceSamples(live, inspector);
  private @Nullable ServiceChart prepared;

  static BrowserRoot mount(String host) {
    return BrowserRoot.mount(host, new ServiceDemo()::render);
  }

  static IntoElement fallback() {
    var demo = new ServiceDemo();
    var data = demo.view.visible().series();
    var latest = data.latest();
    var chart = new ServiceChart(demo.view.visible(), Optional.empty());
    var spike = data.slice(ServiceFeed.spike(0));
    var prior = demo.view.overview().previous(spike.window()).orElseThrow().source();
    var selected = ServicePeriod.of(spike);
    return demo.panel()
        .child(demo.title("Recorded minute"))
        .child(chart.totals)
        .child(ServiceFilters.summary(demo.view.visible()))
        .child(chart.timeline.key())
        .child(readout(latest.orElseThrow()))
        .child(
            PlotFrame.stack(
                    card(chart.latency, latest, Optional.empty(), svg -> svg),
                    card(chart.traffic, latest, Optional.empty(), svg -> svg))
                .rowGap(px(14)))
        .child(
            chart.distribution.panel(
                latest, latest, Optional.empty(), svg -> svg, (_, value) -> value, (_, bar) -> bar))
        .child(inspection(chart.peak.orElseThrow(), "Peak p95"))
        .child(note())
        .child(strong("Latency spike compared with the preceding 11 seconds"))
        .child(selected.totals())
        .child(selected.compare(ServicePeriod.of(prior)))
        .child(
            chart
                .observations()
                .child(chart.samples(Optional.empty(), sample -> text(clock(sample.time())))));
  }

  private ServiceChart chart(RegularSeries<Report> data) {
    if (prepared == null || prepared.series() != data.series()) {
      prepared = new ServiceChart(data, filters.previous());
    }
    return prepared;
  }

  private LiveContent render(LiveContext context) {
    var root = context.root();
    var time = overview.controls(root);
    var data = filters.visible();
    var chart = chart(data);
    var active = cursor.current(chart.readings);
    var position = cursor.position(chart.readings);
    var pinned = filters.pinned().filter(_ -> filters.sameFilters());
    var tree =
        LiveElement.of(panel())
            .child(
                Live.compose(at -> {
                  var bind = new Bindings(root, at);
                  var plots =
                      cursor
                          .link(
                              root,
                              at,
                              chart.readings,
                              sample -> {
                                var pair = sample.value();
                                pair.current().or(pair::reference).ifPresent(filters::pin);
                              })
                          .tooltip((hint, sample) ->
                              hint.text(chart.hint(sample))
                                  .maxInlineSize(CssLength.min(dvw(85), rem(21)))
                                  .p(px(10))
                                  .rounded(px(8))
                                  .bg(INK)
                                  .textColor(BASE)
                                  .fontSize(rem(.875)));
                  Function<Sample<Aligned<Report>>, String> label = chart::reading;
                  var header =
                      title(view.following() ? "Live" : "Paused")
                          .child(
                              bind.button(
                                  primary(view.following() ? "Pause" : "Follow live"),
                                  this::toggle));
                  return fragment(
                      header,
                      navigation(time, bind),
                      range(time, bind),
                      filters.controls(bind),
                      chart.totals,
                      chart.comparison,
                      chart.timeline.key(),
                      readout(chart, active),
                      PlotFrame.stack(
                              card(
                                  chart.latency,
                                  active,
                                  pinned,
                                  plots.plot(latency, chart.latency.plot(), label)),
                              card(
                                  chart.traffic,
                                  active,
                                  pinned,
                                  plots.plot(requests, chart.traffic.plot(), label)))
                          .rowGap(px(14)),
                      chart.distribution.panel(
                          active,
                          position,
                          pinned,
                          plots.plot(density, chart.distribution.heat, chart::heatReading),
                          (bucket, count) ->
                              inspector.count(
                                  bind,
                                  position.orElseThrow().value().current().orElseThrow(),
                                  bucket,
                                  count),
                          (bucket, bar) -> filters.band(bind, bucket, bar)),
                      detail(chart, bind),
                      small(
                              "Arrows pause live updates to inspect seconds. Tab keeps your place across charts. Enter pins a second. Escape clears the cursor. Click or tap to keep the counts at a second. Choose a count to inspect the requests.")
                          .textColor(DIM),
                      note(),
                      checkouts.render(bind),
                      bind.place(samples.render(root, chart)),
                      bind.place(inspector.dialog(root, panel)));
                }));
    return tree.child(live.watch("feed", panel, Duration.ofSeconds(1), overview::dragging));
  }

  private IntoElement range(TimeControls time, Bindings bind) {
    return div(
            div(bind.place(overview)).fontSize(px(11)).textColor(DIM),
            div(bind.place(time.endpoints("Start", "End"))).accentColor(MINT).fontSize(px(14)),
            small(
                    "Overview of all checkouts · 60 seconds retained. Drag to select seconds or tap to center. Use + and − to zoom, arrows to pan, Home to reset and Escape to cancel.")
                .textColor(DIM))
        .grid()
        .gap(px(8))
        .minInlineSize(zero());
  }

  private IntoElement detail(ServiceChart chart, Bindings bind) {
    var row = row();
    var pinned = filters.pinned();
    if (pinned.isPresent()) {
      var pin = pinned.orElseThrow();
      var current = view.viewport();
      boolean outside = !current.window().contains(pin.time());
      boolean expired = !current.domain().contains(pin.time());
      var title =
          expired
              ? "Pinned · outside retained history"
              : !filters.sameFilters()
                  ? "Pinned · different filters"
                  : outside ? "Pinned · outside this window" : "Pinned";
      row.child(inspection(pin, title));
      if ((outside || !filters.sameFilters()) && !expired) {
        row.child(
            bind.button(
                control("Reveal pin"),
                () -> {
                  filters.restorePin();
                  if (outside) {
                    view.navigate(view.viewport().centered(pin.time()));
                  }
                }));
      }
      row.child(bind.button(control("Clear pin"), filters::unpin));
    } else {
      chart.peak.ifPresent(peak ->
          row.child(inspection(peak, "Peak p95"))
              .child(bind.button(control("Pin peak"), () -> filters.pin(peak))));
    }
    return row;
  }

  private void toggle() {
    live.toggle();
    if (view.following()) {
      checkouts.collapse();
    }
  }

  private TagElement panel() {
    return section()
        .id(panel)
        .tabIndex(-1)
        .ariaLabel("Checkout service health")
        .bg(BASE)
        .textColor(INK)
        .fontFamily(FontStack.Generic.SYSTEM_UI)
        .tabularNums()
        .maxInlineSize(px(1050))
        .mx(auto())
        .p(CssLength.min(dvw(4), px(24)))
        .rounded(px(18))
        .grid()
        .gridColumns(TrackList.of(GridTrack.flexible()))
        .gap(px(14));
  }

  private TagElement title(String status) {
    return row()
        .child(
            div(
                kicker("SERVICE MONITOR   /   SIMULATED"),
                h1("Checkout").my(px(2)).fontSize(px(29))))
        .child(
            row()
                .child(strong(status).textColor(status.equals("Paused") ? GOLD : MINT))
                .child(kicker(clock(view.viewport().domain().end()))));
  }

  private TagElement navigation(TimeControls time, Bindings bind) {
    var zoom = row();
    for (int n : new int[] {60, 30, 15}) {
      var button =
          control(n + " s")
              .on(State.PRESSED, s -> s.bg(MINT).textColor(BASE).border(Border.hairline(MINT)));
      zoom.child(
          bind.place(
              time.preset(
                  button,
                  n,
                  current ->
                      filters
                          .pinned()
                          .map(Sample::time)
                          .filter(current.domain()::contains)
                          .orElse(current.window().timeAt(.5)))));
    }
    var spike = ServiceTimeline.comparableSpike(view.viewport().domain());
    zoom.child(
        bind.button(
            control(spike.isPresent() ? "Compare spike" : "Compare latest 15 s"),
            () -> {
              var current = view.viewport();
              if (spike.isPresent()) {
                var range = spike.orElseThrow();
                view.navigate(current.brush(range.start(), range.end()));
              } else {
                view.navigate(current.centeredBuckets(current.domain().end(), 15));
              }
            }));
    var pan = row();
    for (int direction : new int[] {-1, 1}) {
      var button = control(direction < 0 ? "Earlier" : "Later");
      pan.child(bind.place(time.panBuckets(button, direction * 5L)));
    }
    return row().child(zoom).child(pan);
  }

  private static TagElement primary(String text) {
    return control(text)
        .border(Border.hairline(MINT))
        .bg(MINT)
        .textColor(BASE)
        .on(State.HOVER, s -> s.bg(INK));
  }

  private static TagElement readout(ServiceChart chart, Optional<Sample<Aligned<Report>>> active) {
    if (chart.series().samples().isEmpty()) {
      return strong("No reports in this interval").textColor(GOLD);
    }
    var reading = active.orElseThrow();
    var report = reading.value().current();
    return report.isPresent()
        ? readout(report.orElseThrow())
        : strong(chart.reading(reading)).textColor(GOLD);
  }

  private static TagElement readout(Sample<Report> active) {
    var sample = active.value();
    var reading = row().child(kicker("SAMPLE   " + clock(active.time())).textColor(INK));
    if (!sample.hasMatches()) {
      return reading.child(small("No matching requests this second").textColor(DIM));
    }
    return reading
        .child(
            small(
                    "Slowest   ·   "
                        + sample.slowest().service()
                        + "   ·   "
                        + sample.longest()
                        + " ms")
                .textColor(DIM))
        .child(
            small(ServiceFeed.errors(sample.failed())).textColor(sample.failed() == 0 ? DIM : RED));
  }

  private static TagElement inspection(Sample<Report> point, String mode) {
    var report = point.value();
    var checkout = report.slowest();
    return div(
            kicker(mode + "   /   " + clock(point.time()) + "   /   p95 " + report.p95() + " ms")
                .textColor(MINT),
            div(
                    strong(checkout.service() + " · " + checkout.millis() + " ms"),
                    small("Slowest request " + checkout.id() + " · " + checkout.result())
                        .textColor(DIM))
                .flex()
                .itemsCenter()
                .flexWrap()
                .gap(px(10))
                .mt(px(4)))
        .attr("class", "inspection")
        .borderInlineStart(Border.solid(px(3), MINT))
        .px(px(12))
        .py(px(4));
  }

  private static TagElement note() {
    return small(
            text(
                "Traffic gaps mark missing reports. Latency also skips seconds without matches. The dashed line is the median. The area above the median extends to "),
            span("p95")
                .underline()
                .tabIndex(0)
                .tooltip(t -> t.text("95% of requests finished within this time.").p(px(9))),
            span("."))
        .textColor(DIM);
  }
}
