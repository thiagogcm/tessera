package dev.nthings.tessera.visualization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import dev.nthings.tessera.visualization.Distribution.Bucket;
import java.util.List;
import java.util.Map;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

class TimeHeatmapTest {
  @Test
  void reportsEveryThousandMillisecondsShareOneGridAcrossPeriodsAndCells() {
    var data =
        new TimeSeries<>(
            new TimeWindow(0, 5000),
            LongStream.rangeClosed(0, 5)
                .mapToObj(i -> new TimeSeries.Sample<>(1000 * i, Distribution.of(10 * i)))
                .toList());
    var seconds = data.regular(1000);
    var earlier = seconds.previous(new TimeWindow(3000, 5000)).orElseThrow();
    assertThat(earlier.source().window()).isEqualTo(new TimeWindow(0, 2000));
    assertThat(earlier.at(4000).orElseThrow().time()).isEqualTo(1000);
    var heat = new TimeHeatmap(seconds, 500, 60, Bands.splitAt(25));
    assertThat(heat.pick(100.5).orElseThrow().time()).isEqualTo(1000);
    assertThat(heat.pick(150).orElseThrow().time()).isEqualTo(2000);
    assertThatIllegalArgumentException()
        .isThrownBy(() -> seconds.previous(new TimeWindow(3100, 4100)));
    assertThatIllegalArgumentException().isThrownBy(() -> data.regular(2500));
  }

  @Test
  void aRangeCountsRequestsAcrossUnequalReportsAndLeavesTheGapUnobserved() {
    long first = Long.MAX_VALUE - 4;
    var history = new RollingSeries<Distribution>(5, 1, Distribution::merge);
    history.add(first, Distribution.of(40, 40, 40, 40, 40, 40, 40, 40, 40, 40));
    history.add(first + 1, Distribution.of(400, 300));
    history.add(first + 3, Distribution.of());
    history.add(first + 4, Distribution.of(9_000));
    history.add(first, Distribution.of(40, 40, 40, 40, 40, 40, 40, 40, 40, 200));
    var view = history.snapshot(first + 4).view();
    view.navigate(view.viewport().brush(first, first + 3));
    var heat = new TimeHeatmap(view.visible(), 300, 80, Bands.splitAt(100, 200, 400));

    // 19 fast checkouts, then 200, 300 and 400. The 21st request is the 95th percentile.
    assertThat(heat.total().size()).isEqualTo(22);
    assertThat(heat.total().percentile(50)).hasValue(40);
    assertThat(heat.total().percentile(95)).hasValue(300);
    assertThat(heat.total().percentile(100)).hasValue(400);
    assertThat(heat.histogram()).extracting(Bucket::count).containsExactly(19L, 0L, 2L, 1L);
    assertThat(heat.pick(0, 70).orElseThrow().value().count()).isEqualTo(19);
    assertThat(heat.pick(100, 10).orElseThrow().value().count()).isEqualTo(1);
    assertThat(heat.pick(200, 10)).isEmpty();
    assertThat(heat.pick(300, 10).orElseThrow().value().count()).isZero();
    assertThat(heat.pick(301, 10)).isEmpty();
    assertThat(heat.pick(100, -1)).isEmpty();
  }

  @Test
  void anUnreportedIntervalHasNoLatencyEstimateOrPickableCells() {
    var heat =
        new TimeHeatmap(
            new TimeSeries<Distribution>(new TimeWindow(8, 9), List.of()).regular(1),
            200,
            60,
            Bands.splitAt(100));
    assertThat(heat.total().percentile(95)).isEmpty();
    assertThat(heat.histogram()).extracting(Bucket::count).containsExactly(0L, 0L);
    assertThat(heat.pick(20, 50)).isEmpty();
    assertThatIllegalArgumentException().isThrownBy(() -> heat.total().quantile(1, 0));
    assertThatIllegalArgumentException().isThrownBy(() -> Bands.splitAt(100, 100));
    assertThatIllegalArgumentException().isThrownBy(() -> Distribution.counted(Map.of(1L, -1L)));
  }
}
