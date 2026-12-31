package dev.nthings.tessera.visualization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.util.Random;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

class RollingSeriesTest {
  @Test
  void foldsLateObservationsWithoutFillingGapsOrRewritingSnapshots() {
    var history = new RollingSeries<Integer>(4, 1, Integer::sum);
    assertThat(history.snapshot(9).series().samples()).isEmpty();
    history.add(11, 0);
    history.add(9, 5);
    var before = history.snapshot(10).series();
    assertThat(before.window()).isEqualTo(new TimeWindow(8, 11));
    assertThat(history.add(7, 9)).isFalse();
    assertThat(history.add(9, 4)).isTrue();
    assertThat(history.snapshot(12).series().samples())
        .containsExactly(new Sample<>(9, 9), new Sample<>(11, 0));
    assertThat(history.snapshot(13).series().samples()).containsExactly(new Sample<>(11, 0));
    assertThat(history.snapshot(Long.MAX_VALUE).series().samples()).isEmpty();
    assertThat(history.add(Long.MIN_VALUE, 3)).isFalse();
    assertThat(before.samples()).containsExactly(new Sample<>(9, 5), new Sample<>(11, 0));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new RollingSeries<Integer>(1, 1, Integer::sum));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new RollingSeries<Integer>(3, 1, Integer::sum).snapshot(Long.MIN_VALUE));
  }

  @Test
  void checkingForAMissingReportDoesNotEvictOlderReadings() {
    var reports = new RollingSeries<Integer>(4, 1, Integer::sum);
    reports.add(6, 3);
    reports.add(8, 5);
    assertThat(reports.at(12)).isEmpty();
    assertThat(reports.at(6)).contains(new Sample<>(6L, 3));
    var view = reports.snapshot(8).series();
    assertThat(view.at(7)).isEmpty();
    assertThat(view.at(8)).contains(new Sample<>(8L, 5));
    assertThat(view.latest()).contains(new Sample<>(8L, 5));
    assertThat(reports.snapshot(13).series().latest()).isEmpty();
    assertThat(reports.at(8)).isEmpty();
  }

  @Test
  void rejectsMisalignedClockAdvancesWithoutLosingRetainedHistory() {
    var reports = new RollingSeries<Integer>(3, 1000, Integer::sum);
    reports.add(-500, 4);
    assertThatIllegalArgumentException().isThrownBy(() -> reports.snapshot(5000));
    assertThatIllegalArgumentException().isThrownBy(() -> reports.add(0, 2));
    assertThat(reports.snapshot(1500).series().samples()).containsExactly(new Sample<>(-500, 4));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new RollingSeries<Integer>(3, Long.MAX_VALUE, Integer::sum));
  }

  @Test
  void anyArrivalOrderKeepsExactlyTheReportsInsideTheHorizon() {
    for (var seed = 0; seed < 500; seed++) {
      var random = new Random(seed);
      var step = 1 + random.nextInt(3) * 499L;
      var origin = random.nextBoolean() ? -7 : Long.MAX_VALUE - 60 * step;
      var history = new RollingSeries<Integer>(5, step, Integer::sum);
      var received = new TreeMap<Long, Integer>();
      var latest = Long.MIN_VALUE;
      for (var i = 0; i < 25; i++) {
        var time = origin + step * random.nextInt(i + 6);
        latest = Math.max(latest, time);
        var first = latest - 4 * step;
        if (random.nextInt(4) == 0) {
          history.snapshot(time);
        } else {
          assertThat(history.add(time, i)).as("seed %d", seed).isEqualTo(time >= first);
          received.merge(time, i, Integer::sum);
        }
        received.headMap(first).clear();
        var series = history.snapshot(time).series();
        assertThat(series.window()).isEqualTo(new TimeWindow(first, latest));
        assertThat(series.samples())
            .as("seed %d", seed)
            .isEqualTo(
                received.entrySet().stream()
                    .map(report -> new Sample<>(report.getKey(), report.getValue()))
                    .toList());
      }
    }
  }
}
