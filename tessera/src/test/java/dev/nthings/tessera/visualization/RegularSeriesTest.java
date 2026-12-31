package dev.nthings.tessera.visualization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.util.List;
import org.junit.jupiter.api.Test;

class RegularSeriesTest {
  @Test
  void adjacentPeriodsKeepBothEndpointsAndTranslateGapsByElapsedTime() {
    var history =
        new TimeSeries<>(
            new TimeWindow(34, 39),
            List.of(
                new Sample<>(34, 12),
                new Sample<>(36, 0),
                new Sample<>(37, 5),
                new Sample<>(38, 3)));
    var selection = new TimeWindow(37, 39);
    var previous = history.regular(1).previous(selection).orElseThrow();
    assertThat(previous.source().window()).isEqualTo(new TimeWindow(34, 36));
    assertThat(previous.at(37)).contains(new Sample<>(34, 12));
    assertThat(previous.at(38)).isEmpty();
    assertThat(previous.sourceTime(38)).isEqualTo(35);
    assertThat(previous.at(39)).contains(new Sample<>(36, 0));
    assertThat(history.regular(1).previous(new TimeWindow(36, 38))).isEmpty();
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new SeriesReference<>(previous.source(), new TimeWindow(37, 40)));
  }

  @Test
  void aRetainedOutageDiffersFromAnEvictedBaselineAtTheEarliestTick() {
    long start = Long.MIN_VALUE;
    var history =
        new TimeSeries<>(new TimeWindow(start, start + 7), List.of(new Sample<>(start + 5, 3)));
    assertThat(history.regular(1).previous(history.window())).isEmpty();
    var outage = history.regular(1).previous(new TimeWindow(start + 4, start + 7)).orElseThrow();
    assertThat(outage.source().samples()).isEmpty();
    var later = new SeriesReference<>(history, new TimeWindow(Long.MAX_VALUE - 7, Long.MAX_VALUE));
    assertThat(later.at(Long.MAX_VALUE - 2)).contains(new Sample<>(start + 5, 3));
  }
}
