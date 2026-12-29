package dev.nthings.tessera.visualization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class SeriesTest {
  @Test
  void foldsLateObservationsWithoutFillingGapsOrRewritingSnapshots() {
    var history = new RollingSeries<Integer>(4, Integer::sum);
    assertThat(history.snapshot(9).samples()).isEmpty();
    history.add(11, 0);
    history.add(9, 5);
    var before = history.snapshot(10);
    assertThat(before.window()).isEqualTo(new TimeWindow(8, 11));
    assertThat(history.add(7, 9)).isFalse();
    assertThat(history.add(9, 4)).isTrue();
    assertThat(history.snapshot(12).samples())
        .containsExactly(new Sample<>(9, 9), new Sample<>(11, 0));
    assertThat(history.snapshot(13).samples()).containsExactly(new Sample<>(11, 0));
    assertThat(history.snapshot(Long.MAX_VALUE).samples()).isEmpty();
    assertThat(history.add(Long.MIN_VALUE, 3)).isFalse();
    assertThat(before.samples()).containsExactly(new Sample<>(9, 5), new Sample<>(11, 0));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new RollingSeries<Integer>(1, Integer::sum));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new RollingSeries<Integer>(3, Integer::sum).snapshot(Long.MIN_VALUE));
  }

  @Test
  void binarySearchRespectsBoundsGapsAndEpochPrecision() {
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
  void snapshotsShareUnmodifiedBucketsAndExactReadsLeaveTheClockAlone() {
    var history = new RollingSeries<Integer>(4, Integer::sum);
    assertThat(history.at(Long.MAX_VALUE)).isEmpty();
    history.add(6, 3);
    history.add(8, 5);
    var first = history.snapshot(8);
    assertThat(history.at(6).orElseThrow()).isSameAs(first.samples().getFirst());
    assertThat(history.at(Long.MAX_VALUE)).isEmpty();
    assertThat(first.at(7)).isEmpty();
    assertThat(first.at(8)).isEqualTo(first.latest());
    assertThat(first.at(9)).isEmpty();
    assertThat(history.snapshot(4)).isSameAs(first);
    assertThat(history.add(4, 1)).isFalse();
    assertThat(history.snapshot(8)).isSameAs(first);
    history.add(6, 4);
    var next = history.snapshot(8);
    assertThat(next.samples().getFirst().value()).isEqualTo(7);
    assertThat(next.samples().getLast()).isSameAs(first.samples().getLast());
    assertThat(first.samples().getFirst().value()).isEqualTo(3);
    assertThat(history.snapshot(9)).isNotSameAs(next);
    assertThat(history.snapshot(13).latest()).isEmpty();
    assertThat(history.at(8)).isEmpty();
  }
}
