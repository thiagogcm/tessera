package dev.nthings.tessera.components;

import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import dev.nthings.tessera.visualization.LinearScale;
import dev.nthings.tessera.visualization.RollingSeries;
import dev.nthings.tessera.visualization.SeriesPlot;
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
}
