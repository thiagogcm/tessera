package example;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.input;
import static dev.nthings.tessera.css.CssLength.pct;
import static dev.nthings.tessera.css.CssLength.px;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.browser.TimeBrush;
import dev.nthings.tessera.browser.TimeSlider;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.TouchAction;
import dev.nthings.tessera.visualization.Interval;
import dev.nthings.tessera.visualization.IntervalPlot;
import dev.nthings.tessera.visualization.IntervalSeries;
import dev.nthings.tessera.visualization.TimeViewport;
import dev.nthings.tessera.visualization.TimeWindow;
import java.util.List;

public class Brush {
  private final IntervalSeries<String> tasks = new IntervalSeries<>(List.of(
      new Interval<>("build", 0, 4, "Compile"),
      new Interval<>("test", 4, 10, "Unit tests")));
  private TimeViewport view = TimeViewport.full(new TimeWindow(0, 10));
  private final IntervalPlot<String> plot = new IntervalPlot<>(tasks, view.domain(), 500, 24);
  private final ElementRef ruler = ElementRef.scoped("overview");
  private final TimeBrush brush = TimeBrush.svg(ruler, plot.width(), ElementRef.scoped("preview"),
      (_, point) -> plot.pick(point.x(), point.y()).ifPresent(this::zoom));

  private void zoom(Interval<String> task) {
    view = view.brush(task.start(), task.end());
  }

  private TagElement overview() {
    var svg = plot.svg("Task overview").id(ruler).tabIndex(0).block()
        .inlineSize(pct(100)).blockSize(px(plot.height()))
        .touchAction(TouchAction.PAN_Y_PINCH_ZOOM);
    for (var bar : plot.bars()) {
      svg.child(bar.rect().fill(CssColor.srgb(0x028477)));
    }
    return svg;
  }

  private LiveElement slider(TimeSlider end, String label) {
    return end.bind(input(InputType.RANGE).ariaLabel(label), view, n -> n + " s", next -> view = next);
  }

  private LiveElement render(BrowserRoot root) {
    var surface = brush.bind(root, LiveElement.of(overview()), view, next -> view = next);
    var panel = LiveElement.of(div("Drag to zoom. Home resets the range."))
        .child(LiveElement.of(div().relative()).child(surface)
            .child(brush.overlay().bg(CssColor.srgb(0xffc777, .6))))
        .child(slider(TimeSlider.START, "Start"))
        .child(slider(TimeSlider.END, "End"))
        .child(div(view.window().start() + "–" + view.window().end() + " s"));
    for (var task : tasks.rows()) {
      panel.child(LiveElement.of(dev.nthings.tessera.core.Elements.button(task.value()))
          .onClick(root.update(() -> zoom(task))));
    }
    return panel;
  }

  public BrowserRoot mount(String hostId) {
    return BrowserRoot.mount(hostId, context -> render(context.root()));
  }

  public static void main(String[] args) {
    var example = new Brush();
    assert example.overview() != null;
    assert example.slider(TimeSlider.START, "Start").intoLiveTree() != null;
    example.zoom(example.plot.pick(320, 36).orElseThrow());
    assert example.view.window().equals(new TimeWindow(4, 10));
  }
}
