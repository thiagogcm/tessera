package example;

import module java.base;
import module dev.nthings.tessera.browser;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

public class Brush {
  private final IntervalSeries<String> tasks = new IntervalSeries<>(List.of(
      new Interval<>("build", 0, 4, "Compile"),
      new Interval<>("test", 4, 10, "Unit tests")));
  private final TimeNavigation navigation = TimeNavigation.full(new TimeWindow(0, 10));
  private final IntervalPlot<String> plot = new IntervalPlot<>(tasks, navigation.viewport().domain(), 500, 24);
  private final TimeBrush brush = TimeBrush.svg(plot, (_, task) -> zoom(task));

  private void zoom(Interval<String> task) {
    navigation.navigate(navigation.viewport().brush(task.start(), task.end()));
  }

  private TagElement overview() {
    var svg = plot.svg("Task overview").block()
        .inlineSize(pct(100)).blockSize(px(plot.height()));
    for (var bar : plot.bars()) {
      svg.child(bar.rect().fill(CssColor.srgb(0x028477)));
    }
    return svg;
  }

  private TagElement render(BrowserRoot root) {
    var surface = brush.bind(root, overview(), navigation);
    var panel = div("Drag to zoom. Home resets the range.")
        .child(div().relative().child(surface)
            .child(brush.overlay().bg(CssColor.srgb(0xffc777, .6))))
        .child(new TimeControls(navigation, n -> n + " s").endpoints("Start", "End"));
    for (var task : tasks.rows()) {
      panel.child(button(task.value())
          .onClick(() -> zoom(task)));
    }
    return panel;
  }

  public BrowserRoot mount(String hostId) {
    return BrowserRoot.mount(hostId, context -> render(context.root()));
  }

  public static void main(String[] args) {
    var example = new Brush();
    example.zoom(example.plot.pick(320, 36).orElseThrow());
    assert example.navigation.viewport().window().equals(new TimeWindow(4, 10));
  }
}
