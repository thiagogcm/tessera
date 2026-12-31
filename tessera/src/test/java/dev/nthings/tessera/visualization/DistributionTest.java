package dev.nthings.tessera.visualization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.nthings.tessera.visualization.Distribution.Bucket;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

class DistributionTest {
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
  void statisticsMatchTheSortedObservations() {
    for (var seed = 0; seed < 300; seed++) {
      var random = new Random(seed);
      var observations = random.longs(1 + random.nextInt(40), -20, 20).sorted().toArray();
      var split = random.nextInt(observations.length + 1);
      var data =
          Distribution.of(Arrays.copyOfRange(observations, 0, split))
              .merge(Distribution.of(Arrays.copyOfRange(observations, split, observations.length)));
      assertThat(data.size()).isEqualTo(observations.length);
      for (var percent = 0; percent <= 100; percent++) {
        var rank = Math.max(1, Math.ceilDiv(percent * observations.length, 100));
        assertThat(data.percentile(percent))
            .as("p%d of %s", percent, Arrays.toString(observations))
            .hasValue(observations[rank - 1]);
      }
      var first = random.nextInt(-22, 20);
      for (var bucket : data.histogram(Bands.splitAt(first, first + 1 + random.nextInt(20)))) {
        assertThat(bucket.count())
            .as("%s of %s", bucket.band(), Arrays.toString(observations))
            .isEqualTo(Arrays.stream(observations).filter(bucket.band()::contains).count());
      }
    }
  }
}
