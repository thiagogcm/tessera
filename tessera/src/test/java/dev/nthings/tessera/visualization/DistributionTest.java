package dev.nthings.tessera.visualization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.nthings.tessera.visualization.Distribution.Bucket;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DistributionTest {
  @Test
  void reportsEveryThousandMillisecondsShareOneGridAcrossPeriodsAndCells() {
    var data =
        new TimeSeries<>(
            new TimeWindow(0, 5000),
            java.util.stream.LongStream.rangeClosed(0, 5)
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
  void aPickedBandFiltersNewReportsEvenWhenTheirCountsChange() {
    var bands = Bands.splitAt(100, 700);
    var tail = Distribution.of(700).histogram(bands).getLast().band();
    var latency = CrossFilter.<Long, Bands.Band>by(bands::bandOf);
    var filter = new CrossFilter<Long>().where(latency, tail);
    var observations = List.of(699L, 700L, 820L);
    assertThat(filter.matches(observations)).containsExactly(700L, 820L);
    assertThat(filter.counts(latency, observations)).containsEntry(tail, 2L);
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
  void splitValuesBelongToTheUpperBandEvenAtTheLimitsOfTheUnit() {
    var data = Distribution.of(Long.MIN_VALUE, -2, -1, 0, 1, 2, 2, Long.MAX_VALUE);
    var histogram = data.histogram(Bands.splitAt(-1, 2, Long.MAX_VALUE));
    assertThat(histogram).extracting(Bucket::count).containsExactly(2L, 3L, 2L, 1L);
    assertThat(histogram.get(1).band().contains(2)).isFalse();
    assertThat(histogram.get(2).band().contains(2)).isTrue();
    assertThat(data.percentile(0)).hasValue(Long.MIN_VALUE);
    assertThat(data.percentile(50)).hasValue(0);
    assertThat(data.percentile(100)).hasValue(Long.MAX_VALUE);
  }

  @Test
  void nearestRankHandlesLargeFrequenciesAndRejectsOverlappingPopulationsThatOverflow() {
    long half = Long.MAX_VALUE / 2;
    var data = Distribution.counted(Map.of(35L, half, 80L, half + 1));
    assertThat(data.percentile(50)).hasValue(80);
    assertThat(data.quantile(999, 1000)).hasValue(80);
    assertThatThrownBy(() -> data.merge(Distribution.of(35)))
        .isInstanceOf(ArithmeticException.class);
    var bulk = Distribution.counted(Map.of(10L, 999L, 2000L, 1L));
    assertThat(bulk.quantile(999, 1000)).hasValue(10);
    assertThat(bulk.merge(Distribution.of(120)).quantile(999, 1000)).hasValue(120);
  }

  @Test
  void poolingAddsTheCountsOfSharedValuesInAnyOrder() {
    var a = Distribution.of(30, 10, 30, -5);
    var b = Distribution.counted(Map.of(30L, 4L, 20L, 1L, 99L, 0L));
    var pooled = Distribution.combine(List.of(b, Distribution.of(), a));
    var bands = Bands.splitAt(0, 11, 21, 31);
    assertThat(pooled.histogram(bands))
        .extracting(Bucket::count)
        .containsExactly(1L, 1L, 1L, 6L, 0L);
    assertThat(pooled.size()).isEqualTo(9);
    assertThat(pooled.histogram(bands)).isEqualTo(a.merge(b).histogram(bands));
    assertThat(Distribution.combine(List.of()).percentile(50)).isEmpty();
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
