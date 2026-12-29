package example;

import static dev.nthings.tessera.core.Elements.button;
import static dev.nthings.tessera.core.Elements.div;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.browser.TimeCursor;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.visualization.LinearScale;
import dev.nthings.tessera.visualization.RollingSeries;
import dev.nthings.tessera.visualization.SeriesMetric;
import dev.nthings.tessera.visualization.SeriesPlot;
import dev.nthings.tessera.visualization.SeriesView;
import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.time.Duration;

public class Monitor {
  private static final SeriesMetric<Integer> MAX =
      new SeriesMetric<>("Max", CssColor.srgb(0x066e68), n -> n, n -> (int) n + " ms");

  private final RollingSeries<Integer> history = new RollingSeries<>(60, Math::max);
  private final SeriesView<Integer> view;
  private final TimeCursor cursor = new TimeCursor();
  private final ElementRef surface = ElementRef.scoped("latency");

  public Monitor(long second) {
    view = new SeriesView<>(history.snapshot(second));
  }

  // Call on the UI thread for each observed request. A second with no requests stays empty.
  public void observe(long second, int millis) {
    history.add(second, millis);
  }

  private void refresh(long second) {
    view.update(history.snapshot(second));
  }

  private static String describe(Sample<Integer> s) {
    return s.time() + " s · " + MAX.reading(s.value());
  }

  private LiveContent render(BrowserRoot root) {
    var data = view.visible();
    var plot = new SeriesPlot<>(data, new LinearScale(0, 1000), 800, 140);
    var chart = plot.chart("Maximum latency per second", CssColor.srgb(0xd8e5eb),
        plot.window().ticks(2, t -> (t - plot.window().end()) + " s"),
        plot.scale().ticks(2, n -> (int) n + " ms")).line(MAX);
    var active = cursor.current(data);
    var panel = LiveElement.of(div())
        .child(chart.legend(active))
        .child(Live.compose(at -> chart.layout(active, svg ->
            at.place(cursor.bind(root, surface, svg, plot, Monitor::describe, view::pin)))))
        .child(div(active.map(s -> "Time " + s.time() + " s").orElse("Waiting for observations")))
        .child(div(view.pinned().map(Monitor::describe).orElse("No pin")))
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
    if (view.following()) {
      panel.child(Live.effect("refresh", services ->
          services.visibleInterval(surface, Duration.ofSeconds(1),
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
    monitor.observe(3, 95);
    monitor.refresh(3);
    var sample = monitor.view.visible().at(1).orElseThrow();
    assert sample.value() == 220;
    assert monitor.view.visible().at(2).isEmpty();
    assert monitor.cursor.current(monitor.view.visible()).orElseThrow().time() == 3;
    monitor.view.pin(sample);
    monitor.refresh(80);
    assert monitor.view.visible().samples().size() == 2;
    monitor.view.follow();
    assert monitor.view.visible().samples().isEmpty();
    assert monitor.view.pinned().orElseThrow().equals(sample);
  }
}
