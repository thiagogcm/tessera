package dev.nthings.tessera.visualization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.util.List;
import org.junit.jupiter.api.Test;

class SeriesViewTest {
  @Test
  void comparesTheSameBucketsAfterAClockChangeAndALateCorrection() {
    for (long step : new long[] {1, 1000}) {
      long epoch = -123;
      var reports = new RollingSeries<Integer>(60, step, Integer::sum);
      for (int i = 0; i < 60; i++) {
        if (i != 44) {
          reports.add(epoch + i * step, i);
        }
      }
      var first = reports.snapshot(epoch + 59 * step);
      assertThat(first.series().samples()).hasSize(59);
      var view = first.view();
      var selected = view.viewport().centeredBuckets(first.window().end(), 15);
      var previous = first.previous(selected.window()).orElseThrow();
      assertThat(previous.at(selected.window().end())).isEmpty();
      reports.add(epoch + 44 * step, 6);
      view.update(reports.snapshot(first.window().end()));
      view.navigate(selected);
      var readings = view.overview().map(n -> n * 2).filter(n -> n > 0);
      assertThat(readings.previous(selected.window()).orElseThrow().at(selected.window().end()))
          .contains(new Sample<>(epoch + 44 * step, 12));
      assertThat(reports.snapshot(epoch + 60 * step).series().samples()).hasSize(59);
      assertThat(reports.at(epoch)).isEmpty();
    }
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
  void aBrushAcrossMissingSecondsStillSelectsThreeBucketsInMilliseconds() {
    long t = Long.MAX_VALUE - 5000;
    var series =
        new TimeSeries<>(
                new TimeWindow(t, t + 5000),
                List.of(
                    new Sample<>(t, 14), new Sample<>(t + 2000, 0),
                    new Sample<>(t + 3000, 7), new Sample<>(t + 5000, 2)))
            .regular(1000);
    var view = series.view();
    view.navigate(view.viewport().brush(t + 4900, t + 2700));
    assertThat(view.viewport().window()).isEqualTo(new TimeWindow(t + 3000, t + 5000));
    var prior = view.overview().previous(view.viewport().window()).orElseThrow();
    assertThat(prior.at(t + 4000)).isEmpty();
    assertThat(prior.at(t + 5000)).contains(new Sample<>(t + 2000, 0));
    view.navigate(view.viewport().panTime(-1800).zoom(8, 0));
    assertThat(view.viewport().window()).isEqualTo(new TimeWindow(t + 1000, t + 2000));
    view.follow();
    assertThatIllegalArgumentException()
        .isThrownBy(() ->
            view.update(
                new TimeSeries<>(series.window(), List.of(new Sample<>(t + 42, 5))).regular(1)));
    assertThat(view.visible()).isEqualTo(series);
    // A short preset near the right edge includes the missing second, even in epoch milliseconds.
    view.navigate(view.viewport().centeredBuckets(t + 5000, 4));
    assertThat(view.visible().series().window()).isEqualTo(new TimeWindow(t + 2000, t + 5000));
    assertThat(view.visible().series().samples()).hasSize(3);
  }

  @Test
  void navigatingFreezesTheEntireSnapshotUntilFollow() {
    var history = new RollingSeries<Integer>(60, 1, Integer::sum);
    history.add(23, 10);
    history.add(59, 5);
    var view = history.snapshot(59).view();
    view.navigate(view.viewport().brush(27, 20));
    assertThat(view.following()).isFalse();
    assertThat(view.viewport().window()).isEqualTo(new TimeWindow(20, 27));
    assertThat(view.overview().series().samples()).hasSize(2);
    assertThat(view.visible().series().samples()).hasSize(1);
    var sample = view.visible().series().samples().getFirst();
    history.add(23, 40);
    assertThat(view.update(history.snapshot(60))).isFalse();
    assertThat(view.visible().series().samples()).containsExactly(sample);
    history.add(140, 4);
    view.update(history.snapshot(140));
    assertThat(view.visible().series().samples()).containsExactly(sample);
    var stale = view.viewport();
    view.follow();
    assertThat(view.following()).isTrue();
    assertThat(view.viewport().window()).isEqualTo(new TimeWindow(81, 140));
    assertThat(view.visible().series().samples().getFirst().value()).isEqualTo(4);
    assertThatIllegalArgumentException().isThrownBy(() -> view.navigate(stale));
    assertThat(view.following()).isTrue();
  }

  @Test
  void repeatingTheCurrentRangeLeavesALiveDisplayRunning() {
    var history = new RollingSeries<Integer>(60, 1, Integer::sum);
    var view = history.snapshot(59).view();
    view.navigate(view.viewport().centeredBuckets(30, 60));
    assertThat(view.following()).isTrue();
    history.add(60, 4);
    assertThat(view.update(history.snapshot(60))).isTrue();
    assertThat(view.visible().series().latest()).isPresent();
  }

  @Test
  void anEmptyPausedWindowStaysEmptyUntilFollow() {
    var history = new RollingSeries<String>(3, 1, String::concat);
    var view = history.snapshot(7).view();
    view.pause();
    history.add(8, "first");
    view.update(history.snapshot(8));
    assertThat(view.visible().series().samples()).isEmpty();
    view.follow();
    assertThat(view.visible().series().samples().getFirst().value()).isEqualTo("first");
  }

  @Test
  void pollingDistinguishesAnIdleFeedFromACorrectionToTheSameSecond() {
    var history = new RollingSeries<Integer>(60, 1, Integer::sum);
    history.add(32, 2);
    var view = history.snapshot(59).view();

    assertThat(view.update(history.snapshot(59))).isFalse();
    history.add(32, 5);
    assertThat(view.update(history.snapshot(59))).isTrue();
    assertThat(view.visible().series().at(32).orElseThrow().value()).isEqualTo(7);
    assertThat(view.update(history.snapshot(59))).isFalse();
    assertThat(view.update(history.snapshot(92))).isTrue();
    assertThat(view.visible().series().samples()).isEmpty();
  }

  @Test
  void aFrozenWindowIgnoresCorrectionsUntilTheReaderResumes() {
    var history = new RollingSeries<Integer>(60, 1, Integer::sum);
    history.add(10, 1);
    history.add(25, 2);
    var view = history.snapshot(59).view();
    TimeNavigation controls = view;
    controls.navigate(controls.viewport().centeredBuckets(25, 15));
    var rendered = view.visible().series();
    assertThat(rendered.window()).isEqualTo(new TimeWindow(18, 32));
    assertThat(rendered.samples()).hasSize(1);
    history.add(25, 3);
    view.update(history.snapshot(59));
    assertThat(view.viewport().window()).isEqualTo(new TimeWindow(18, 32));
    assertThat(view.visible().series().samples().getFirst().value()).isEqualTo(2);
    view.follow();
    assertThat(view.viewport().window()).isEqualTo(new TimeWindow(0, 59));
    assertThat(view.visible().series().latest().orElseThrow().value()).isEqualTo(5);
    assertThat(view.following()).isTrue();
  }
}
