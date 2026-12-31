package dev.nthings.tessera.visualization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.List;
import org.junit.jupiter.api.Test;

class IntervalPlotTest {
  @Test
  void barsKeepTheirLaneAndPointHitsAtTheFarEdge() {
    var left = new Interval<>("a", -10, 4, "fetch");
    var hidden = new Interval<>("b", 12, 20, "compile");
    var point = new Interval<>("c", 10, 10, "done");
    var series = new IntervalSeries<>(List.of(left, hidden, point));
    var window = new TimeWindow(0, 10);
    var plot = new IntervalPlot<>(series, window, 100, 8);
    assertThat(plot.bars())
        .containsExactly(
            new IntervalPlot.Bar<>(left, 0, 1, 40, 6), new IntervalPlot.Bar<>(point, 99, 17, 1, 6));
    assertThat(plot.pick(0, 0)).contains(left);
    assertThat(plot.pick(41, 5)).isEmpty();
    assertThat(plot.pick(50, 10)).isEmpty();
    assertThat(plot.pick(99, 19)).contains(point);
    assertThat(plot.pick(100, 20)).contains(point);
    assertThat(plot.pick(Double.NaN, 20)).isEmpty();
    assertThat(plot.pick(100, 24)).isEmpty();
    assertThat(new IntervalPlot<>(new IntervalSeries<>(List.of()), window, 200, 8).pick(0, 0))
        .isEmpty();
    assertThatIllegalArgumentException().isThrownBy(() -> new IntervalPlot<>(series, window, 0, 2));
  }
}
