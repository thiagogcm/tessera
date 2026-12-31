package example;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.css.CssLength.px;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.visualization.Interval;
import dev.nthings.tessera.visualization.IntervalSeries;
import dev.nthings.tessera.visualization.LinearScale;
import dev.nthings.tessera.visualization.SeriesMetric;
import dev.nthings.tessera.visualization.SeriesPlot;
import dev.nthings.tessera.visualization.TimeSeries;
import dev.nthings.tessera.visualization.TimeSeries.Sample;
import dev.nthings.tessera.visualization.TimeWindow;
import dev.nthings.tessera.visualization.PlotFrame;
import java.util.List;

public class Waterfall {
  public static void main(String[] args) {
    var tasks =
        new IntervalSeries<>(
            List.of(
                new Interval<>("build", 0, 4, "Compile"),
                new Interval<>("unit", 4, 10, "Unit tests"),
                new Interval<>("lint", 4, 7, "Lint")));
    var window = new TimeWindow(0, 10);
    var body = dev.nthings.tessera.core.Elements.main(h1("Build"));
    var ticks = window.ticks(2, seconds -> seconds + " s");
    body.child(PlotFrame.labels(ticks));
    for (var task : tasks.rows()) {
      var lane = div(task.value() + " · " + task.duration() + " s");
      window
          .clip(task)
          .ifPresent(mark ->
              lane.child(
                  mark.bar()
                      .blockSize(px(8))
                      .bg(CssColor.srgb(0x028477))));
      body.child(lane.key(task.key()));
    }
    // Report concurrency at every task boundary. Each count holds until the next change.
    var changes = new TimeSeries<>(window, List.of(
        new Sample<>(0, 1), new Sample<>(4, 2), new Sample<>(7, 1), new Sample<>(10, 0)));
    var plot = new SeriesPlot<>(changes, new LinearScale(0, 2), 500, 96, window.duration());
    var running = new SeriesMetric<Integer>(
        n -> n, n -> (int) n + " tasks");
    var chart = plot.chart("Concurrent tasks", CssColor.srgb(0xcbd5e1),
        ticks, plot.scale().ticks(2, n -> Integer.toString((int) n))).step(running.trace("Running", CssColor.srgb(0x028477)));
    var atFour = changes.at(4);
    body.child(div("At 4 s").child(chart.legend(atFour))).child(chart.layout(atFour));
    var page = Compiler.forPage().compile(PageDocument.of("Build", body));
    assert page.html().contains("Unit tests · 6 s");
    assert page.html().contains("2 tasks");
  }
}
