package dev.nthings.tessera.visualization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class SeriesTest {
  @Test
  void comparingPeriodsKeepsEarlierOnlyReadingsAtTheirOriginalTime() {
    var window = new TimeWindow(Long.MAX_VALUE - 4, Long.MAX_VALUE);
    var selected =
        new TimeSeries<>(
            window, List.of(new Sample<>(Long.MAX_VALUE - 4, 0), new Sample<>(Long.MAX_VALUE, 32)));
    var reference =
        new TimeSeries<>(
            new TimeWindow(Long.MIN_VALUE, Long.MIN_VALUE + 4),
            List.of(new Sample<>(Long.MIN_VALUE + 1, 80), new Sample<>(Long.MIN_VALUE + 4, 27)));
    var compared = selected.align(Optional.of(new SeriesReference<>(reference, window)));
    var first = compared.samples().getFirst();
    assertThat(first.value().current().orElseThrow().value()).isZero();
    assertThat(first.value().reference()).isEmpty();
    var previousOnly = compared.step(first.time(), 1).orElseThrow();
    assertThat(previousOnly.time()).isEqualTo(Long.MAX_VALUE - 3);
    assertThat(previousOnly.value().current()).isEmpty();
    assertThat(previousOnly.value().reference()).contains(new Sample<>(Long.MIN_VALUE + 1, 80));
    var pair = compared.step(previousOnly.time(), 1).orElseThrow().value();
    assertThat(pair.current().orElseThrow().value() - pair.reference().orElseThrow().value())
        .isEqualTo(5);
  }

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
  void observationLookupRespectsGapsAndEpochPrecision() {
    long end = Long.MAX_VALUE;
    var a = new Sample<>(end - 4, "a");
    var b = new Sample<>(end, "b");
    var list = new ArrayList<>(List.of(a, b));
    var all = new TimeSeries<>(new TimeWindow(end - 5, end), list);
    list.clear();
    assertThat(all.nearest(Long.MIN_VALUE)).contains(a);
    assertThat(all.nearest(end - 2)).contains(a);
    assertThat(all.nearest(end - 1)).contains(b);
    assertThat(all.step(a.time(), 1)).contains(b);
    assertThat(all.step(b.time(), -1)).contains(a);
    assertThat(all.step(b.time(), 1)).isEmpty();
    assertThat(all.step(a.time(), -1)).isEmpty();
    assertThat(all.slice(new TimeWindow(end - 3, end - 1)).nearest(end)).isEmpty();
    assertThat(all.slice(new TimeWindow(end - 1, end)).samples()).containsExactly(b);
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new TimeSeries<>(all.window(), List.of(a, a)));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new TimeSeries<>(all.window(), List.of(b, a)));
    assertThatIllegalArgumentException().isThrownBy(() -> all.slice(new TimeWindow(0, 2)));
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
