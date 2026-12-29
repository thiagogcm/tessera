package example;

import static dev.nthings.tessera.core.Elements.button;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.input;
import static dev.nthings.tessera.css.CssLength.px;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.browser.TimeBrush;
import dev.nthings.tessera.browser.TimeCursor;
import dev.nthings.tessera.browser.TimeSlider;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.visualization.Distribution;
import dev.nthings.tessera.visualization.Bands;
import dev.nthings.tessera.visualization.LinearScale;
import dev.nthings.tessera.visualization.RegularSeries;
import dev.nthings.tessera.visualization.RollingSeries;
import dev.nthings.tessera.visualization.SeriesChart;
import dev.nthings.tessera.visualization.SeriesMetric;
import dev.nthings.tessera.visualization.SeriesPlot;
import dev.nthings.tessera.visualization.SeriesView;
import dev.nthings.tessera.visualization.TimeHeatmap;
import dev.nthings.tessera.visualization.TimeSeries;
import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.time.Duration;
import java.util.Optional;

public class Monitor {
  private static final int WIDTH = 800;
  private static final CssColor GREEN = CssColor.srgb(0x066e68);
  private static final SeriesMetric<Distribution> P95 =
      new SeriesMetric<>(
          data -> data.percentile(95).orElseThrow(), n -> (int) n + " ms");

  private final RollingSeries<Distribution> history = new RollingSeries<>(60, Distribution::merge);
  private final SeriesView<Distribution> view;
  private final TimeBrush brush;
  private SeriesChart<Distribution> overview;
  private SeriesChart<Distribution> detail;
  private IntoElement distribution;
  private Optional<Sample<Distribution>> pinned = Optional.empty();
  private final TimeCursor cursor = new TimeCursor();
  private final ElementRef surface = ElementRef.scoped("latency");

  public Monitor(long second) {
    view = history.snapshot(second).regular(1).view();
    brush = TimeBrush.svg(WIDTH, (_, point) -> {
      var current = view.viewport();
      view.navigate(current.centered(current.domain().timeAt(point.x() / WIDTH), 14));
    });
  }

  // Send batches of observed requests to the UI thread. Missing reports stay gaps.
  public void observe(long second, long... millis) {
    if (millis.length > 0) history.add(second, Distribution.of(millis));
  }

  private boolean refresh(long second) {
    return !brush.dragging() && view.update(history.snapshot(second));
  }

  private static String describe(Sample<Distribution> s) {
    return s.time() + " s · " + P95.reading(s.value());
  }

  private static SeriesChart<Distribution> chart(TimeSeries<Distribution> data, String title, int height) {
    var plot = new SeriesPlot<>(data, new LinearScale(0, 1000), WIDTH, height);
    return plot.chart(title, CssColor.srgb(0xd8e5eb),
        plot.window().ticks(2, t -> t + " s"),
        plot.scale().ticks(2, n -> (int) n + " ms")).line(P95.as("p95", GREEN));
  }

  private static TimeHeatmap heatmap(RegularSeries<Distribution> data) {
    return new TimeHeatmap(data, WIDTH, 112, Bands.splitAt(100, 200, 500));
  }

  private static IntoElement distribution(TimeHeatmap heat) {
    var p95 = heat.total().percentile(95);
    if (p95.isEmpty()) return div("Waiting for requests");
    var frame = heat.frame(heat.window().ticks(2, n -> n + " s"), heat.ticks());
    var gray = CssColor.srgb(0xd8e5eb);
    var cells = heat.cells(count -> count == 0 ? gray : GREEN);
    var svg = frame.svg("Latency in ms. Green marks observed requests.", gray).child(cells);
    var card = div("Selected p95 " + p95.orElseThrow() + " ms").child(frame.layout(svg));
    for (var bucket : heat.histogram()) {
      card.child(div(bucket.band().label() + " ms · " + bucket.count() + " requests"));
    }
    return card;
  }

  private void pin(Sample<Distribution> sample) {
    view.pause();
    pinned = Optional.of(sample);
  }

  private LiveContent render(BrowserRoot root) {
    var data = view.visible().series();
    var full = view.overview().series();
    if (overview == null || overview.plot().series() != full) {
      overview = chart(full, "Select a range", 64);
    }
    if (detail == null || detail.plot().series() != data) {
      detail = chart(data, "95th percentile per second", 140);
      distribution = distribution(heatmap(view.visible()));
    }
    var chart = detail;
    var active = cursor.current(data);
    var panel = LiveElement.of(div())
        .child(brush.overview(root, overview, view, GREEN))
        .child(TimeSlider.START.bind(input(InputType.RANGE).ariaLabel("Start"), view, n -> n + " s"))
        .child(TimeSlider.END.bind(input(InputType.RANGE).ariaLabel("End"), view, n -> n + " s"))
        .child(chart.legend(active))
        .child(Live.compose(at -> chart.layout(active,
            cursor.link(root, at, data, this::pin)
                .tooltip((hint, report) -> hint.text(describe(report)).p(px(6)))
                .plot(surface, chart.plot(), Monitor::describe))))
        .child(div(active.map(s -> "Time " + s.time() + " s").orElse("Waiting for observations")))
        .child(distribution)
        .child(div(pinned.map(Monitor::describe).orElse("No pin")))
        .child(LiveElement.of(button(view.following() ? "Pause" : "Follow live"))
            .onClick(root.update(() -> {
              cursor.clear();
              if (view.following()) {
                view.pause();
              } else {
                refresh(System.currentTimeMillis() / 1000);
                view.follow();
              }
            })));
    if (!view.following()) {
      panel.child(Live.compose(at -> {
        var rows = cursor.rows(root);
        var samples = Elements.tbody();
        for (var report : data.samples().reversed()) {
          var open = button(report.time() + " s").ariaLabel("Pin " + describe(report));
          samples.child(Elements.tr(
              Elements.th(at.place(rows.button(report.time(), open, () -> pin(report)))).attr("scope", "row"),
              Elements.td(P95.reading(report.value()))));
        }
        return Elements.table(Elements.caption("p95 by second, newest first"), samples);
      }));
    }
    data.latest().ifPresent(latest -> panel.child(LiveElement.of(button("Inspect latest report"))
        .onClick(root.update(() -> {
          view.pause();
          cursor.seek(latest.time());
          root.services().focus(surface);
        }))));
    if (view.following()) {
      panel.child(Live.effect("refresh", services ->
          services.pollVisible(surface, Duration.ofSeconds(1),
              () -> refresh(System.currentTimeMillis() / 1000))));
    }
    return panel;
  }

  public BrowserRoot mount(String host) {
    return BrowserRoot.mount(host, context -> render(context.root()));
  }

  public static void main(String[] args) {
    var monitor = new Monitor(0);
    monitor.observe(1, 220);
    monitor.observe(1, 170);
    monitor.observe(3, 95, 75, 82);
    monitor.refresh(3);
    var data = monitor.view.visible().series();
    var sample = data.at(1).orElseThrow();
    assert sample.value().percentile(95).orElseThrow() == 220;
    var minute = heatmap(monitor.view.visible());
    assert minute.total().percentile(50).orElseThrow() == 95;
    assert minute.histogram().getFirst().count() == 3;
    assert data.at(2).isEmpty();
    assert monitor.cursor.current(data).orElseThrow().time() == 3;
    monitor.cursor.seek(1);
    assert monitor.cursor.current(data).orElseThrow().equals(sample);
    monitor.view.navigate(monitor.view.viewport().brush(2, 3));
    assert monitor.cursor.preview(monitor.view.visible().series()).isEmpty();
    assert monitor.view.visible().series().at(1).isEmpty();
    assert heatmap(monitor.view.visible()).total().percentile(95).orElseThrow() == 95;
    assert monitor.view.overview().series().at(1).isPresent();
    monitor.view.navigate(monitor.view.viewport().reset());
    monitor.pin(sample);
    monitor.refresh(80);
    assert monitor.view.visible().series().samples().size() == 2;
    monitor.view.follow();
    assert monitor.view.visible().series().samples().isEmpty();
    assert monitor.pinned.orElseThrow().equals(sample);
  }
}
