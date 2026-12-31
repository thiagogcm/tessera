package dev.nthings.tessera.visualization;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class BandsTest {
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

  @ParameterizedTest
  @CsvSource({
    "-5, <0",
    "0, 0–99",
    "99, 0–99",
    "100, 100",
    "101, 101–499",
    "500, ≥500",
    "9223372036854775807, ≥500"
  })
  void labelsNameTheValuesTheirBandHolds(long value, String label) {
    assertThat(Bands.splitAt(0, 100, 101, 500).bandOf(value).label()).isEqualTo(label);
  }

  @Test
  void withoutSplitsOneBandHoldsEverything() {
    var all = Bands.splitAt();
    assertThat(all.intervals()).containsExactly(all.bandOf(Long.MIN_VALUE));
    assertThat(all.bandOf(Long.MAX_VALUE).label()).isEqualTo("All");
  }
}
