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
import dev.nthings.tessera.browser.TimeCursor;
import dev.nthings.tessera.browser.example.ServiceFeed.Report;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Cursor;
import dev.nthings.tessera.css.FontStack;
import dev.nthings.tessera.css.GridTrack;
import dev.nthings.tessera.css.Media;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.TrackList;
import dev.nthings.tessera.visualization.SeriesView;
import dev.nthings.tessera.visualization.TimeSeries;
import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.time.Duration;
import java.util.Comparator;
import java.util.function.BiFunction;

/// A live minute, two synchronized plots and an inspector that survives the rolling horizon.
final class ServiceDemo {
  private final ServiceFeed feed = new ServiceFeed();
  private final SeriesView<Report> view = new SeriesView<>(feed.through(59));
  private final TimeCursor cursor = new TimeCursor();
  private final ElementRef panel = ElementRef.scoped("charts");
  private final ElementRef latency = ElementRef.scoped("latency");
  private final ElementRef requests = ElementRef.scoped("requests");
  private int divisions = 4;

  static BrowserRoot mount(String host) {
    return BrowserRoot.mount(host, new ServiceDemo()::render);
  }

  static IntoElement fallback() {
    var demo = new ServiceDemo();
    var data = demo.view.visible();
    var latest = data.samples().getLast();
    var chart = new ServiceChart(data, latest, demo.view.pinned(), 2);
    return demo.panel(data)
        .child(demo.title("Recorded minute"))
        .child(readout(latest))
        .child(chart.chart(Metric.LATENCY, (_, svg) -> svg.role(Role.IMG)))
        .child(chart.chart(Metric.TRAFFIC, (_, svg) -> svg.role(Role.IMG)))
        .child(inspection(peak(data), "Peak p95"))
        .child(note())
        .child(chart.observations());
  }

  private LiveContent render(LiveContext context) {
    var root = context.root();
    var data = view.visible();
    var active = cursor.preview(data).orElse(data.samples().getLast());
    var chart = new ServiceChart(data, active, view.pinned(), divisions);
    var pinned = view.pinned();
    var inspected = pinned.isPresent() ? pinned.orElseThrow() : peak(data);
    boolean outside =
        inspected.time() < data.window().start() || inspected.time() > data.window().end();
    var tree =
        LiveElement.of(panel(data))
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
                      readout(active),
                      chart.chart(
                          Metric.LATENCY,
                          (plot, svg) ->
                              at.place(
                                  cursor.bind(
                                      root,
                                      latency,
                                      svg.cursor(Cursor.POINTER),
                                      plot,
                                      ServiceDemo::describe,
                                      view::pin))),
                      chart.chart(
                          Metric.TRAFFIC,
                          (plot, svg) ->
                              at.place(
                                  cursor.bind(
                                      root,
                                      requests,
                                      svg.cursor(Cursor.POINTER),
                                      plot,
                                      ServiceDemo::describe,
                                      view::pin))),
                      detail,
                      small(
                              "Move over either chart or use the arrow keys. Click or press Enter to pin a second.")
                          .textColor(DIM),
                      note(),
                      chart.observations());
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

  private static Sample<Report> peak(TimeSeries<Report> data) {
    return data.samples().stream().max(Comparator.comparingInt(s -> s.value().p95())).orElseThrow();
  }

  private TagElement panel(TimeSeries<Report> data) {
    return section()
        .id(panel)
        .ariaLabel("Checkout service health")
        .attr("data-through", Long.toString(data.window().end()))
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
    var domain = viewport.domain();
    var zoom = row();
    for (int n : new int[] {60, 30, 15}) {
      boolean selected = window.duration() == n - 1;
      var button = control(n + " s", selected).ariaPressed(selected);
      zoom.child(
          action.apply(
              button,
              () -> {
                long center =
                    view.pinned()
                        .map(Sample::time)
                        .filter(t -> t >= domain.start() && t <= domain.end())
                        .orElse(window.timeAt(.5));
                long start = Math.clamp(center - n / 2, domain.start(), domain.end() - n + 1);
                view.navigate(viewport.brush(start, start + n - 1));
              }));
    }
    var pan = row();
    for (int direction : new int[] {-1, 1}) {
      var next = viewport.pan(direction * 5L);
      var button = control(direction < 0 ? "Earlier" : "Later", false);
      if (next.equals(viewport)) {
        button.boolAttr("disabled").opacity(.5).cursor(Cursor.DEFAULT);
      }
      pan.child(action.apply(button, () -> view.navigate(next)));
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
            text("Gaps mark missing reports. The shaded band runs from the median to "),
            span("p95")
                .underline()
                .tabIndex(0)
                .tooltip(t -> t.text("95% of requests finished within this time.").p(px(9))),
            span("."))
        .textColor(DIM);
  }
}
