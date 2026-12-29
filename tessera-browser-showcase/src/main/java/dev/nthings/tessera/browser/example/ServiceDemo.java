package dev.nthings.tessera.browser.example;

import static dev.nthings.tessera.browser.example.ServiceChart.*;
import static dev.nthings.tessera.browser.example.ServiceFeed.clock;
import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveContext;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.browser.TimeBrush;
import dev.nthings.tessera.browser.TimeCursor;
import dev.nthings.tessera.browser.TimeSlider;
import dev.nthings.tessera.browser.example.ServiceFeed.Report;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.Placer;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Cursor;
import dev.nthings.tessera.css.FontStack;
import dev.nthings.tessera.css.GridTrack;
import dev.nthings.tessera.css.Media;
import dev.nthings.tessera.css.PositionArea;
import dev.nthings.tessera.css.PositionTry;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.TrackList;
import dev.nthings.tessera.visualization.SamplePlot;
import dev.nthings.tessera.visualization.SeriesChart;
import dev.nthings.tessera.visualization.SeriesView;
import dev.nthings.tessera.visualization.TimeSeries;
import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.time.Duration;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/// A live minute, two synchronized plots and an inspector that survives the rolling horizon.
final class ServiceDemo {
  private final ServiceFeed feed = new ServiceFeed();
  private final SeriesView<Report> view = new SeriesView<>(feed.through(59));
  private final TimeCursor cursor = new TimeCursor();
  private final ServiceFilters filters = new ServiceFilters(view, cursor);
  private final TimeBrush brush =
      TimeBrush.svg(
          WIDTH,
          (_, point) -> {
            var current = view.viewport();
            long at = current.domain().timeAt(point.x() / WIDTH);
            long duration =
                current.window().equals(current.domain()) ? 14 : current.window().duration();
            view.navigate(current.centered(at, duration));
          });
  private final ElementRef panel = ElementRef.scoped("charts");
  private final ElementRef latency = ElementRef.scoped("latency");
  private final ElementRef requests = ElementRef.scoped("requests");
  private final ElementRef density = ElementRef.scoped("request-latencies");
  private final ServiceInspector inspector = new ServiceInspector(view, filters, cursor);
  private final ServiceSamples samples = new ServiceSamples();
  private int divisions = 4;
  private @Nullable ServiceChart prepared;
  private @Nullable SeriesChart<Report> overview;

  static BrowserRoot mount(String host) {
    return BrowserRoot.mount(host, new ServiceDemo()::render);
  }

  static IntoElement fallback() {
    var demo = new ServiceDemo();
    var data = demo.view.visible();
    var latest = data.latest();
    var chart = new ServiceChart(data, Optional.empty(), 2);
    var spike = data.slice(ServiceFeed.spike(0));
    var prior = data.regular(1).previous(spike.window()).orElseThrow().source();
    var selected = ServicePeriod.of(spike);
    return demo.panel()
        .child(demo.title("Recorded minute"))
        .child(chart.totals)
        .child(ServiceFilters.summary(data))
        .child(chart.timeline.key())
        .child(readout(latest.orElseThrow()))
        .child(card(chart.latency, latest, demo.view.pinned(), svg -> svg))
        .child(card(chart.traffic, latest, demo.view.pinned(), svg -> svg))
        .child(
            chart.distribution.panel(
                latest,
                latest,
                demo.view.pinned(),
                svg -> svg,
                (_, value) -> value,
                (_, bar) -> bar))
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

  private ServiceChart chart(TimeSeries<Report> data) {
    if (prepared == null || !prepared.matches(data, divisions)) {
      prepared = new ServiceChart(data, filters.previous(), divisions);
    }
    return prepared;
  }

  private LiveContent render(LiveContext context) {
    var root = context.root();
    var data = filters.visible();
    var active = cursor.current(data);
    var position = cursor.position(data);
    var chart = chart(data);
    String hint = active.map(ServiceChart::hint).orElse("");
    var pinned = view.pinned().filter(_ -> filters.sameFilters());
    var tree =
        LiveElement.of(panel())
            .child(
                Live.compose(at -> {
                  BiFunction<TagElement, Runnable, IntoElement> action =
                      (tag, run) -> at.place(LiveElement.of(tag).onClick(root.update(run)));
                  BiFunction<SeriesChart<Report>, ElementRef, IntoElement> interactive =
                      (panel, surface) ->
                          card(
                              panel,
                              active,
                              pinned,
                              svg ->
                                  plot(
                                      root,
                                      at,
                                      surface,
                                      svg,
                                      // Keep reported zeros reachable when latency has a gap.
                                      chart.traffic.plot(),
                                      sample -> describe(sample) + chart.context(sample.time()),
                                      filters::pin,
                                      hint));
                  var header =
                      title(view.following() ? "Live" : "Paused")
                          .child(
                              action.apply(
                                  control(view.following() ? "Pause" : "Follow live", true),
                                  this::toggle));
                  return fragment(
                      header,
                      navigation(action),
                      range(root, at),
                      filters.controls(at, action),
                      chart.totals,
                      chart.comparison,
                      chart.timeline.key(),
                      active.isPresent()
                          ? readout(active.orElseThrow())
                          : strong("No reports in this interval").textColor(GOLD),
                      interactive.apply(chart.latency, latency),
                      interactive.apply(chart.traffic, requests),
                      chart.distribution.panel(
                          active,
                          position,
                          pinned,
                          svg ->
                              plot(
                                  root,
                                  at,
                                  density,
                                  svg,
                                  chart.distribution.heat,
                                  sample ->
                                      ServiceDistribution.describe(sample)
                                          + chart.context(sample.time()),
                                  column -> data.at(column.time()).ifPresent(filters::pin),
                                  hint),
                          (bucket, value) -> {
                            if (bucket.count() == 0) {
                              return value;
                            }
                            var report = position.orElseThrow();
                            var band = bucket.band();
                            var name =
                                "Inspect "
                                    + ServiceDistribution.label(band)
                                    + " at "
                                    + clock(report.time())
                                    + ", "
                                    + bucket.count()
                                    + (bucket.count() == 1 ? " request" : " requests");
                            return at.place(
                                inspector.trigger(
                                    root,
                                    linkButton(value)
                                        .ariaLabel(name)
                                        .blockSize(px(24))
                                        .inlineSize(pct(100)),
                                    report,
                                    band,
                                    null));
                          },
                          (bucket, bar) -> filters.band(bucket, bar, action)),
                      detail(chart, action),
                      small(
                              "Arrows inspect seconds. Tab keeps your place across charts. Enter pins a second. Escape clears the cursor. Click or tap to keep the counts at a second. Choose a count to inspect the requests.")
                          .textColor(DIM),
                      note(),
                      filters.checkouts(
                          action,
                          checkout ->
                              at.place(
                                  inspector.trigger(
                                      root,
                                      linkButton(text(checkout.id()))
                                          .ariaLabel("Open checkout " + checkout.id()),
                                      data.at(checkout.second()).orElseThrow(),
                                      null,
                                      checkout.id()))),
                      at.place(samples.render(root, chart, view, cursor, inspector)),
                      at.place(inspector.dialog(root, panel)));
                }))
            .child(
                Live.effect(
                    "size",
                    services ->
                        services.observeSize(panel, box -> divisions = box.width() < 550 ? 2 : 6)));
    if (view.following()) {
      tree.child(
          Live.effect(
              "feed",
              services ->
                  services.visibleInterval(
                      panel,
                      Duration.ofSeconds(1),
                      () -> {
                        if (!brush.dragging()) {
                          view.update(feed.read());
                        }
                      })));
    }
    return tree;
  }

  private <T> IntoElement plot(
      BrowserRoot root,
      Placer<LiveContent> at,
      ElementRef surface,
      TagElement svg,
      SamplePlot<T> plot,
      Function<Sample<T>, String> label,
      Consumer<Sample<T>> pin,
      String reading) {
    var current = cursor.current(plot.series());
    if (current.isEmpty()) {
      return svg;
    }
    var anchor = plot.timeAnchor(current.orElseThrow().time());
    svg.cursor(Cursor.POINTER)
        .tooltip(t ->
            t.text(reading)
                .anchoredTo(
                    anchor.ref(),
                    PositionArea.of(PositionArea.Part.BLOCK_START),
                    PositionTry.flip(PositionTry.Flip.BLOCK))
                .maxInlineSize(CssLength.min(dvw(85), rem(21)))
                .p(px(10))
                .rounded(px(8))
                .bg(INK)
                .textColor(BASE)
                .fontSize(rem(.875)));
    return fragment(anchor, at.place(cursor.bind(root, surface, svg, plot, label, pin)));
  }

  static TagElement linkButton(IntoElement content) {
    return button(content)
        .attr("type", "button")
        .cursor(Cursor.POINTER)
        .fontInherit()
        .bg(PANEL)
        .textColor(MINT)
        .border(Border.hairline(GRID))
        .rounded(px(4))
        .underline()
        .p(px(2))
        .on(State.FOCUS_VISIBLE, s -> s.outline(Border.solid(px(2), INK)));
  }

  private IntoElement range(BrowserRoot root, Placer<LiveContent> at) {
    var data = view.overview();
    if (overview == null || overview.plot().series() != data) {
      overview = ServiceChart.overview(data);
    }
    return div(
            div(at.place(brush.overview(root, overview, view, MINT)))
                .fontSize(px(11))
                .textColor(DIM),
            row()
                .child(endpoint(at, "Start", TimeSlider.START))
                .child(endpoint(at, "End", TimeSlider.END)),
            small(
                    "Overview of all checkouts · 60 seconds retained. Drag to select seconds or tap to center. Use + and − to zoom, arrows to pan, Home to reset and Escape to cancel.")
                .textColor(DIM))
        .grid()
        .gap(px(8))
        .minInlineSize(zero());
  }

  private TagElement endpoint(Placer<LiveContent> at, String name, TimeSlider end) {
    var slider = end.bind(input(InputType.RANGE).accentColor(MINT), view, ServiceFeed::clock);
    return dev.nthings.tessera.core.Elements.label(name)
        .child(at.place(slider))
        .flex()
        .itemsCenter()
        .gap(px(8))
        .fontSize(px(14));
  }

  private IntoElement detail(
      ServiceChart chart, BiFunction<TagElement, Runnable, IntoElement> action) {
    var row = row();
    var pinned = view.pinned();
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
            action.apply(
                control("Reveal pin", false),
                () -> {
                  filters.restorePin();
                  if (outside) {
                    var latest = view.viewport();
                    view.navigate(latest.centered(pin.time(), latest.window().duration()));
                  }
                }));
      }
      row.child(action.apply(control("Clear pin", false), view::unpin));
    } else {
      chart.peak.ifPresent(peak ->
          row.child(inspection(peak, "Peak p95"))
              .child(action.apply(control("Pin peak", false), () -> filters.pin(peak))));
    }
    return row;
  }

  private void toggle() {
    cursor.clear();
    if (view.following()) {
      view.pause();
    } else {
      view.update(feed.read());
      filters.collapse();
      view.follow();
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
                ServiceChart.label("SERVICE MONITOR   /   SIMULATED"),
                h1("Checkout").my(px(2)).fontSize(px(29))))
        .child(
            row()
                .child(strong(status).textColor(status.equals("Paused") ? GOLD : MINT))
                .child(ServiceChart.label(clock(view.overview().window().end()))));
  }

  private TagElement navigation(BiFunction<TagElement, Runnable, IntoElement> action) {
    var viewport = view.viewport();
    var window = viewport.window();
    var zoom = row();
    for (int n : new int[] {60, 30, 15}) {
      boolean selected = window.duration() == n - 1;
      var button = control(n + " s", selected).ariaPressed(selected);
      zoom.child(
          action.apply(
              button,
              () -> {
                var current = view.viewport();
                long center =
                    view.pinned()
                        .map(Sample::time)
                        .filter(current.domain()::contains)
                        .orElse(current.window().timeAt(.5));
                view.navigate(current.centered(center, n - 1L));
              }));
    }
    var spike = ServiceTimeline.comparableSpike(viewport.domain());
    zoom.child(
        action.apply(
            control(spike.isPresent() ? "Compare spike" : "Compare latest 15 s", false),
            () -> {
              var current = view.viewport();
              if (spike.isPresent()) {
                var range = spike.orElseThrow();
                view.navigate(current.brush(range.start(), range.end()));
              } else {
                view.navigate(current.centered(current.domain().end(), 14));
              }
            }));
    var pan = row();
    for (int direction : new int[] {-1, 1}) {
      var next = viewport.pan(direction * 5L);
      var button = control(direction < 0 ? "Earlier" : "Later", false);
      if (next.equals(viewport)) {
        button.boolAttr("disabled").opacity(.5).cursor(Cursor.DEFAULT);
      }
      pan.child(action.apply(button, () -> view.navigate(view.viewport().pan(direction * 5L))));
    }
    return row().child(zoom).child(pan);
  }

  static TagElement control(String text, boolean selected) {
    return button(text)
        .attr("type", "button")
        .fontInherit()
        .fontSize(px(14))
        .fontWeight(600)
        .cursor(Cursor.POINTER)
        .rounded(px(8))
        .px(px(13))
        .py(px(8))
        .border(Border.hairline(selected ? MINT : GRID))
        .bg(selected ? MINT : PANEL)
        .textColor(selected ? BASE : INK)
        .on(State.HOVER, s -> s.bg(selected ? INK : GRID))
        .on(Media.FORCED_COLORS, s -> s.underline());
  }

  private static TagElement readout(Sample<Report> active) {
    var sample = active.value();
    var reading =
        row()
            .attr("class", "reading")
            .child(ServiceChart.label("SAMPLE   " + clock(active.time())).textColor(INK));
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
            small(sample.failed() == 1 ? "1 error" : sample.failed() + " errors")
                .textColor(sample.failed() == 0 ? DIM : RED));
  }

  private static TagElement inspection(Sample<Report> point, String mode) {
    var report = point.value();
    var checkout = report.slowest();
    return div(
            ServiceChart.label(
                    mode + "   /   " + clock(point.time()) + "   /   p95 " + report.p95() + " ms")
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
