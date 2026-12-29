package dev.nthings.tessera.browser.example;

import static dev.nthings.tessera.browser.example.ServiceChart.*;
import static dev.nthings.tessera.browser.example.ServiceFeed.clock;
import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.Events;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveContext;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.browser.TimeCursor;
import dev.nthings.tessera.browser.example.ServiceFeed.Report;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Cursor;
import dev.nthings.tessera.css.FontStack;
import dev.nthings.tessera.css.GridTrack;
import dev.nthings.tessera.css.Media;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.TrackList;
import dev.nthings.tessera.visualization.SeriesChart;
import dev.nthings.tessera.visualization.SeriesView;
import dev.nthings.tessera.visualization.TimeSeries;
import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.time.Duration;
import java.util.function.BiFunction;
import org.jspecify.annotations.Nullable;

/// A live minute, two synchronized plots and an inspector that survives the rolling horizon.
final class ServiceDemo {
  private final ServiceFeed feed = new ServiceFeed();
  private final SeriesView<Report> view = new SeriesView<>(feed.through(59));
  private final TimeCursor cursor = new TimeCursor();
  private final ElementRef panel = ElementRef.scoped("charts");
  private final ElementRef latency = ElementRef.scoped("latency");
  private final ElementRef requests = ElementRef.scoped("requests");
  private final ElementRef sampleList = ElementRef.scoped("samples");
  private boolean expanded;
  private int divisions = 4;
  private @Nullable ServiceChart prepared;

  static BrowserRoot mount(String host) {
    return BrowserRoot.mount(host, new ServiceDemo()::render);
  }

  static IntoElement fallback() {
    var demo = new ServiceDemo();
    var data = demo.view.visible();
    var latest = data.latest();
    var chart = new ServiceChart(data, 2);
    return demo.panel()
        .child(demo.title("Recorded minute"))
        .child(readout(latest.orElseThrow()))
        .child(card(chart.latency, latest, demo.view.pinned(), svg -> svg))
        .child(card(chart.traffic, latest, demo.view.pinned(), svg -> svg))
        .child(inspection(chart.peak, "Peak p95"))
        .child(note())
        .child(chart.observations(true));
  }

  private ServiceChart chart(TimeSeries<Report> data) {
    if (prepared == null || !prepared.matches(data, divisions)) {
      prepared = new ServiceChart(data, divisions);
    }
    return prepared;
  }

  private LiveContent render(LiveContext context) {
    var root = context.root();
    var data = view.visible();
    var active = cursor.current(data);
    var chart = chart(data);
    var pinned = view.pinned();
    var inspected = pinned.orElse(chart.peak);
    boolean outside = !data.window().contains(inspected.time());
    var tree =
        LiveElement.of(panel())
            .child(
                Live.compose(at -> {
                  BiFunction<TagElement, Runnable, IntoElement> action =
                      (tag, run) ->
                          at.place(
                              LiveElement.of(tag)
                                  .onClick(
                                      root.update(() -> {
                                        cursor.clear();
                                        run.run();
                                      })));
                  BiFunction<SeriesChart<Report>, ElementRef, IntoElement> interactive =
                      (panel, surface) ->
                          card(
                              panel,
                              active,
                              pinned,
                              svg ->
                                  at.place(
                                      cursor.bind(
                                          root,
                                          surface,
                                          svg.cursor(Cursor.POINTER),
                                          panel.plot(),
                                          ServiceDemo::describe,
                                          view::pin)));
                  var header =
                      title(view.following() ? "Live" : "Paused")
                          .child(
                              action.apply(
                                  control(view.following() ? "Pause" : "Follow live", true),
                                  this::toggle));
                  var detail =
                      row()
                          .child(
                              inspection(
                                  inspected,
                                  pinned.isEmpty()
                                      ? "Peak p95"
                                      : outside ? "Pinned · outside this window" : "Pinned"));
                  detail.child(
                      pinned.isPresent()
                          ? action.apply(control("Clear pin", false), view::unpin)
                          : action.apply(control("Pin peak", false), () -> view.pin(inspected)));
                  return fragment(
                      header,
                      navigation(action),
                      readout(active.orElseThrow()),
                      interactive.apply(chart.latency, latency),
                      interactive.apply(chart.traffic, requests),
                      detail,
                      small(
                              "Move over either chart or use the arrow keys. Click or press Enter to pin a second.")
                          .textColor(DIM),
                      note(),
                      at.place(
                          LiveElement.of(chart.observations(expanded).id(sampleList))
                              .on(
                                  Events.TOGGLE,
                                  _ ->
                                      root.update(() -> expanded = root.services().open(sampleList))
                                          .run())));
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
                      panel, Duration.ofSeconds(1), () -> view.update(feed.read()))));
    }
    return tree;
  }

  private void toggle() {
    if (view.following()) {
      view.pause();
    } else {
      view.update(feed.read());
      view.follow();
    }
  }

  private TagElement panel() {
    return section()
        .id(panel)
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

  private static TagElement control(String text, boolean selected) {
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

  private static String describe(Sample<Report> s) {
    return clock(s.time())
        + ", p95 "
        + s.value().p95()
        + " ms, "
        + s.value().requests()
        + " requests, "
        + s.value().failed()
        + (s.value().failed() == 1 ? " error" : " errors");
  }

  private static TagElement readout(Sample<Report> active) {
    var sample = active.value();
    return row()
        .attr("class", "reading")
        .child(ServiceChart.label("SAMPLE   " + clock(active.time())).textColor(INK))
        .child(
            small("Slowest   ·   " + sample.cause() + "   ·   " + sample.longest() + " ms")
                .textColor(DIM))
        .child(
            small(sample.failed() == 1 ? "1 error" : sample.failed() + " errors")
                .textColor(sample.failed() == 0 ? DIM : RED));
  }

  private static TagElement inspection(Sample<Report> point, String mode) {
    var report = point.value();
    return div(
            ServiceChart.label(
                    mode + "   /   " + clock(point.time()) + "   /   p95 " + report.p95() + " ms")
                .textColor(MINT),
            div(
                    strong(report.cause() + " · " + report.longest() + " ms"),
                    small("Slowest request").textColor(DIM))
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
            text("Gaps mark missing reports. The dashed line is the median. The band extends to "),
            span("p95")
                .underline()
                .tabIndex(0)
                .tooltip(t -> t.text("95% of requests finished within this time.").p(px(9))),
            span("."))
        .textColor(DIM);
  }
}
