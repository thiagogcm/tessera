package dev.nthings.tessera.components;

import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.RenderedPage.renderMain;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.visualization.BandScale;
import dev.nthings.tessera.visualization.LinearScale;
import dev.nthings.tessera.visualization.PlotFrame;
import dev.nthings.tessera.visualization.RollingSeries;
import dev.nthings.tessera.visualization.SeriesPlot;
import dev.nthings.tessera.visualization.TimeWindow;
import org.junit.jupiter.api.Test;

class SeriesPlotTest {
  @Test
  void preservesGapsAndClosesEachBandInReverseOrder() {
    var data = new RollingSeries<Integer>(5, Integer::sum);
    data.add(0, 1);
    data.add(1, 3);
    data.add(4, 2);
    var plot = new SeriesPlot<>(data.snapshot(4), new LinearScale(0, 4), 100, 40);
    var svg =
        plot.svg("Latency")
            .children(
                plot.line(n -> n),
                plot.step(n -> n),
                plot.area(n -> n, 0),
                plot.band(n -> n - 1, n -> n));
    var shapes = renderMain(svg).element("svg").select("path");
    assertThat(shapes)
        .extracting(el -> el.attr("d"))
        .containsExactly(
            "M0 30L25 10M100 20L100 20",
            "M0 30L25 30L25 10M100 20L100 20",
            "M0 30L25 10L25 40L0 40ZM100 20L100 40Z",
            "M0 30L25 10L25 20L0 40ZM100 20L100 30Z");
    assertThat(plot.pick(25).orElseThrow().value()).isEqualTo(3);
    assertThat(plot.pick(90).orElseThrow().value()).isEqualTo(2);
    assertThat(plot.pick(-1)).isEmpty();
    data.add(2, 2);
    var withGap = new SeriesPlot<>(data.snapshot(4), plot.scale(), 100, 40);
    assertThat(withGap.pick(75).orElseThrow().time()).isEqualTo(2);
    assertThat(withGap.pick(75.01).orElseThrow().time()).isEqualTo(4);
    var empty = new SeriesPlot<>(data.snapshot(30), plot.scale(), 100, 40);
    assertThat(empty.pick(0)).isEmpty();
    assertThat(
            renderMain(empty.svg("Empty").child(empty.line(n -> n))).element("path").hasAttr("d"))
        .isFalse();
  }

  @Test
  void explicitCadenceSeparatesMissingReportsAndClosesAreasWithTwoCorners() {
    var data = new RollingSeries<Integer>(41, Integer::sum);
    for (int i : new int[] {0, 10, 20, 40}) {
      data.add(i, i / 10);
    }
    var plot = new SeriesPlot<>(data.snapshot(40), new LinearScale(0, 4), 100, 40, 10);
    var paths =
        renderMain(plot.svg("Time").children(plot.line(n -> n), plot.area(n -> n, 0)))
            .element("svg")
            .select("path");
    assertThat(paths)
        .extracting(p -> p.attr("d"))
        .containsExactly(
            "M0 40L25 30L50 20M100 0L100 0", "M0 40L25 30L50 20L50 40L0 40ZM100 0L100 40Z");
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new SeriesPlot<>(plot.series(), plot.scale(), 100, 40, 0));
  }

  @Test
  void theFrameUsesTheSameProjectedTicksAsItsSurfaceAndSelection() {
    long end = Long.MAX_VALUE;
    var data = new RollingSeries<Integer>(4, Integer::sum);
    data.add(end - 1, 3);
    var plot = new SeriesPlot<>(data.snapshot(end), new LinearScale(0, 4), 120, 40);
    assertThat(plot.timeAt(plot.x(end - 1))).isEqualTo(end - 1);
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
    assertThat(surface.select("line")).hasSize(8);
    assertThat(surface.select("line").get(4).attr("x1")).isEqualTo("80");
    assertThat(surface.select("line").get(7).attr("x1")).isEqualTo("80");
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
    assertThat(lines).hasSize(5);
    assertThat(lines.get(3).attr("x1")).isEqualTo("50");
    assertThat(lines.get(4).attr("x1")).isEqualTo("150");
    assertThat(chart.element("main").text()).contains("North", "South", "-10 degrees");
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new PlotFrame(0, 1, java.util.List.of(), java.util.List.of()));
  }
}
