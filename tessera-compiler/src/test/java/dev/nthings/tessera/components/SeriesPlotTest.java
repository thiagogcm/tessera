package dev.nthings.tessera.components;

import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.RenderedPage.renderMain;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.visualization.BandScale;
import dev.nthings.tessera.visualization.Interval;
import dev.nthings.tessera.visualization.LinearScale;
import dev.nthings.tessera.visualization.PlotFrame;
import dev.nthings.tessera.visualization.RollingSeries;
import dev.nthings.tessera.visualization.SeriesMetric;
import dev.nthings.tessera.visualization.SeriesPlot;
import dev.nthings.tessera.visualization.TimeWindow;
import java.util.List;
import org.junit.jupiter.api.Test;

class SeriesPlotTest {
  @Test
  void aRetainedSelectionReadsCorrectionsAndDoesNotStickToAnEdgeAfterEviction() {
    var data = new RollingSeries<Integer>(3, 1, Integer::sum);
    data.add(1, 4);
    var pin = data.at(1);
    data.add(1, 3);
    data.add(2, 11);
    var count =
        new SeriesMetric<Integer>(n -> n, n -> (int) n + " calls")
            .trace("Calls", CssColor.srgb(0x115544));
    var scale = new LinearScale(0, 16);
    var plot = new SeriesPlot<>(data.snapshot(2), scale, 90, 40);
    var chart = plot.chart("Load", CssColor.srgb(0xcccccc), List.of(), List.of()).line(count);
    var report = renderMain(chart.legend(pin), chart.layout(pin));
    assertThat(report.element("main").text()).contains("7 calls");
    var rolled =
        new SeriesPlot<>(data.snapshot(4), scale, 90, 40)
            .chart("Load", CssColor.srgb(0xcccccc), List.of(), List.of())
            .line(count);
    var after = renderMain(rolled.legend(pin), rolled.layout(pin));
    assertThat(after.element("main").text()).isEqualTo("Calls");
    assertThat(after.element("main").select("svg ~ span")).isEmpty();
  }

  @Test
  void pickingUsesProjectedMidpointsEvenAcrossMissingReports() {
    var data = new RollingSeries<Integer>(5, 1, Integer::sum);
    data.add(0, 1);
    data.add(1, 3);
    data.add(4, 2);
    var plot = new SeriesPlot<>(data.snapshot(4), new LinearScale(0, 4), 100, 40);
    assertThat(plot.pick(25).orElseThrow().value()).isEqualTo(3);
    assertThat(plot.pick(90).orElseThrow().value()).isEqualTo(2);
    assertThat(plot.pick(-1)).isEmpty();
    data.add(2, 2);
    var withGap = new SeriesPlot<>(data.snapshot(4), plot.scale(), 100, 40);
    assertThat(withGap.pick(75).orElseThrow().time()).isEqualTo(2);
    assertThat(withGap.pick(75.01).orElseThrow().time()).isEqualTo(4);
    var empty = new SeriesPlot<>(data.snapshot(30), plot.scale(), 100, 40);
    assertThat(empty.pick(0)).isEmpty();
  }

  @Test
  void theFrameUsesTheSameProjectedTicksAsItsSurfaceAndSelection() {
    long end = Long.MAX_VALUE;
    var data = new RollingSeries<Integer>(4, 1, Integer::sum);
    data.add(end - 1, 3);
    var plot = new SeriesPlot<>(data.snapshot(end), new LinearScale(0, 4), 120, 40);
    assertThat(plot.timeAt(80)).isEqualTo(end - 1);
    var frame =
        plot.frame(
            plot.window().ticks(2, n -> (end - n) + " s"),
            plot.scale().ticks(2, n -> (int) n + " ms"));
    var svg =
        frame
            .svg("Duration", CssColor.srgb(123))
            .child(plot.range(new TimeWindow(end - 2, end - 1)).orElseThrow())
            .child(plot.level(3))
            .child(plot.rule(end - 1));
    var html =
        renderMain(frame.layout(svg, plot.marker(plot.series().latest().orElseThrow(), n -> n)));
    var surface = html.element("svg");
    assertThat(surface.attr("role")).isEqualTo("img");
    assertThat(surface.select("line[x1=80][x2=80]")).hasSize(2);
    assertThat(surface.select("rect").attr("width")).isEqualTo("40");
    assertThat(surface.select("rect").attr("x")).isEqualTo("40");
    assertThat(plot.range(new TimeWindow(10, 20))).isEmpty();
  }

  @Test
  void axisLayoutIsIndependentOfTheDataAndSupportsCategoricalCoordinates() {
    var categories = new BandScale<>(java.util.List.of("North", "South"));
    var frame =
        new PlotFrame(
            200,
            80,
            categories.ticks(name -> name),
            new LinearScale(-10, 10).ticks(2, n -> (int) n + " degrees"));
    var chart = renderMain(frame.layout(frame.svg("Regions", CssColor.srgb(123))));
    var lines = chart.element("svg").select("line");
    assertThat(lines.select("line[x1=50][x2=50]")).isNotEmpty();
    assertThat(lines.select("line[x1=150][x2=150]")).isNotEmpty();
    assertThat(chart.element("main").text()).contains("North", "South", "-10 degrees");
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new PlotFrame(0, 1, List.of(), List.of()));
  }

  @Test
  void comparisonReadsEachPeriodIndependentlyAtTheCursor() {
    var data = new RollingSeries<Integer>(6, 1, Integer::sum);
    data.add(10, 3);
    data.add(12, 0);
    data.add(13, 7);
    data.add(14, 5);
    var history = data.snapshot(15);
    var current = history.slice(new TimeWindow(13, 15));
    var plot = new SeriesPlot<>(current, new LinearScale(0, 10), 120, 60);
    var metric = new SeriesMetric<Integer>(n -> n, n -> "" + (int) n);
    var earlier = history.previous(current.window()).orElseThrow();
    var chart =
        plot.chart("Calls", CssColor.srgb(0xcccccc), List.of(), List.of())
            .line(metric.trace("Now", CssColor.srgb(0x115544)))
            .line(metric.trace("Before", CssColor.srgb(0x442211)).against(earlier));
    var both = current.series().at(13);
    var report = renderMain(chart.legend(both), chart.layout(both));
    assertThat(report.element("main").text()).contains("Now 7", "Before 3");
    assertThat(report.element("main").select("svg ~ span")).hasSize(2);
    var gap = current.series().at(14);
    var partial = renderMain(chart.legend(gap), chart.layout(gap));
    assertThat(partial.element("main").text()).contains("Now 5").endsWith("Before");
    assertThat(partial.element("main").select("svg ~ span")).hasSize(1);
  }

  @Test
  void panningClipsASpanAndRemovesAPointAfterItLeavesThePlot() {
    var history = new RollingSeries<Integer>(12, 1, Integer::sum).snapshot(21);
    var spike = new Interval<>("alert", 10, 17, "Slow requests");
    var change = new Interval<>("release", 13, 13, "Rollout");
    var before =
        new SeriesPlot<>(history.slice(new TimeWindow(13, 21)), new LinearScale(0, 10), 120, 60);
    var svg =
        before
            .svg("Latency")
            .child(before.annotation(spike).orElseThrow())
            .child(before.annotation(change).orElseThrow());
    var chart = renderMain(svg);
    assertThat(chart.element("line").attr("x1")).isEqualTo("0");
    assertThat(chart.element("rect").attr("width")).isEqualTo("60");
    var after = new SeriesPlot<>(history.slice(new TimeWindow(14, 20)), before.scale(), 180, 60);
    assertThat(after.annotation(change)).isEmpty();
    assertThat(
            renderMain(after.svg("Latency").child(after.annotation(spike).orElseThrow()))
                .element("rect")
                .attr("width"))
        .isEqualTo("90");
  }
}
