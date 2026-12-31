package dev.nthings.tessera.visualization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class ScaleTest {
  @Test
  void panningKeepsTheRangeLengthAndStopsAtTheDomain() {
    var millis = new TimeViewport(new TimeWindow(42, 60042), new TimeWindow(20042, 35042), 1000);
    assertThat(millis.panBuckets(-5).window()).isEqualTo(new TimeWindow(15042, 30042));
    assertThat(millis.panBuckets(-5).panBuckets(5)).isEqualTo(millis);
    var thirds = new TimeViewport(new TimeWindow(-5, 25), new TimeWindow(4, 16), 3);
    assertThat(thirds.panBuckets(Long.MIN_VALUE).window()).isEqualTo(new TimeWindow(-5, 7));
    assertThat(thirds.panBuckets(Long.MAX_VALUE).window()).isEqualTo(new TimeWindow(13, 25));
  }

  @Test
  void aDragSelectsWholeBucketsOrNothing() {
    var clock = new TimeViewport(new TimeWindow(0, 60000), new TimeWindow(10000, 20000), 1000);
    assertThat(clock.selection(5100, 5400)).isEmpty();
    assertThat(clock.brush(5100, 5400)).isEqualTo(clock);
    assertThat(clock.selection(6600, 5100)).contains(new TimeWindow(5000, 7000));
    assertThat(clock.selection(70000, 90000)).isEmpty();
    assertThat(clock.selection(Long.MAX_VALUE, 58600)).contains(new TimeWindow(59000, 60000));
  }

  @Test
  void movingOneEndpointNeverCrossesTheOther() {
    long t = Long.MAX_VALUE - 5000;
    var view =
        new TimeViewport(new TimeWindow(t, t + 5000), new TimeWindow(t + 1000, t + 3000), 1000);
    assertThat(view.withStart(t + 600).window()).isEqualTo(new TimeWindow(t + 1000, t + 3000));
    assertThat(view.withStart(Long.MIN_VALUE).window()).isEqualTo(new TimeWindow(t, t + 3000));
    assertThat(view.withStart(t + 3000).window()).isEqualTo(new TimeWindow(t + 2000, t + 3000));
    assertThat(view.withEnd(Long.MAX_VALUE).window()).isEqualTo(new TimeWindow(t + 1000, t + 5000));
    assertThat(view.withEnd(Long.MIN_VALUE).window()).isEqualTo(new TimeWindow(t + 1000, t + 2000));
  }

  @Test
  void labelsUseTheSameProjectionAsPicking() {
    var scale = new LinearScale(-20, 60);
    assertThat(scale.valueAt(.25)).isZero();
    assertThat(scale.fraction(100)).isOne();
    assertThat(scale.ticks(4, x -> x + "°").get(1)).isEqualTo(new Tick<>(0.0, .25, "0.0°"));
    assertThat(scale.valueAt(-2)).isEqualTo(-20);
    assertThatIllegalArgumentException().isThrownBy(() -> scale.valueAt(Double.NaN));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new LinearScale(-Double.MAX_VALUE, Double.MAX_VALUE));
    assertThatIllegalArgumentException().isThrownBy(() -> scale.ticks(1001, String::valueOf));
    assertThatIllegalArgumentException().isThrownBy(() -> new Tick<>(1, Double.NaN, ""));
  }

  @Test
  void shortWindowsAndExtremeEpochsStayExact() {
    var window = new TimeWindow(Long.MAX_VALUE - 2, Long.MAX_VALUE);
    assertThat(window.ticks(6, String::valueOf))
        .extracting(Tick::value)
        .containsExactly(window.start(), window.start() + 1, window.end());
    var wide = new TimeWindow(Long.MIN_VALUE, -1);
    assertThat(wide.ticks(1000, String::valueOf))
        .hasSize(1001)
        .last()
        .isEqualTo(new Tick<>(-1L, 1, "-1"));
    assertThatIllegalArgumentException().isThrownBy(() -> wide.ticks(0, String::valueOf));
  }

  @Test
  void categoriesRoundTripAtEdgesAndCenters() {
    var keys = IntStream.range(0, 97).boxed().toList();
    var bands = new BandScale<>(keys);
    for (int key : keys) {
      assertThat(bands.keyAt(key / 97.0)).contains(key);
      assertThat(bands.keyAt((key + .5) / 97)).contains(key);
    }
    assertThat(bands.keyAt(1)).contains(96);
    assertThat(bands.keyAt(-.01)).isEmpty();
    assertThat(bands.ticks(Object::toString).get(48).label()).isEqualTo("48");
    assertThatIllegalArgumentException().isThrownBy(() -> bands.start(97));
    assertThatIllegalArgumentException().isThrownBy(() -> new BandScale<>(List.of()));
    assertThatIllegalArgumentException().isThrownBy(() -> new BandScale<>(List.of("x", "x")));
  }

  @Test
  void navigationIsBoundedAndHonorsThePivot() {
    var full = TimeViewport.full(new TimeWindow(-20, 80));
    var detail = full.zoom(2, .2);
    assertThat(detail.window()).isEqualTo(new TimeWindow(-10, 40));
    assertThat(detail.zoom(.5, .2)).isEqualTo(full);
    assertThat(detail.panBuckets(Long.MIN_VALUE).window()).isEqualTo(new TimeWindow(-20, 30));
    assertThat(detail.panBuckets(Long.MAX_VALUE).window()).isEqualTo(new TimeWindow(30, 80));
    assertThat(detail.brush(200, 50).window()).isEqualTo(new TimeWindow(50, 80));
    assertThat(detail.brush(70, 70)).isEqualTo(detail);
    assertThat(detail.reset()).isEqualTo(full);
    assertThatIllegalArgumentException().isThrownBy(() -> detail.zoom(0, .2));
    assertThatIllegalArgumentException().isThrownBy(() -> detail.zoom(1, Double.NaN));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new TimeViewport(detail.window(), full.domain(), 1));
    var extreme = TimeViewport.full(new TimeWindow(Long.MIN_VALUE, -1));
    assertThat(extreme.zoom(1, .4)).isEqualTo(extreme);
    assertThat(extreme.zoom(Double.MAX_VALUE, 1).window()).isEqualTo(new TimeWindow(-2, -1));
  }

  @Test
  void reapplyingTheHalfMinutePresetKeepsTheSameReportsInSecondsAndMilliseconds() {
    for (long second : new long[] {1, 1000}) {
      var minute = new TimeWindow(0, 59 * second);
      var full = new TimeViewport(minute, minute, second);
      var detail = full.centeredBuckets(30 * second, 30);
      var expected = new TimeWindow(15 * second, 44 * second);
      assertThat(detail.window()).isEqualTo(expected);
      long midpoint = detail.window().timeAt(.5);
      assertThat(detail.centeredBuckets(midpoint, 30).window()).isEqualTo(expected);
      assertThat(detail.centered(midpoint).window()).isEqualTo(expected);
    }
  }

  @Test
  void centeredWindowsKeepTheirDurationAtBothLimitsAndProjectRelativeToTheDomain() {
    var nearLimit = new TimeWindow(Long.MIN_VALUE, Long.MIN_VALUE + 100);
    var navigation = TimeNavigation.full(nearLimit);
    var full = navigation.viewport();
    assertThat(full.centeredBuckets(Long.MIN_VALUE, 15).window().start()).isEqualTo(Long.MIN_VALUE);
    var right = full.centeredBuckets(Long.MAX_VALUE, 15);
    navigation.navigate(right);
    assertThat(navigation.viewport().window().end()).isEqualTo(nearLimit.end());
    assertThat(nearLimit.clip(right.window())).contains(new TimeWindow.Mark(.86, .14));
    assertThat(right.centered(Long.MIN_VALUE + 50).window())
        .isEqualTo(new TimeWindow(Long.MIN_VALUE + 43, Long.MIN_VALUE + 57));
    assertThat(right.centeredBuckets(0, Long.MAX_VALUE)).isEqualTo(full);
    assertThatIllegalArgumentException().isThrownBy(() -> full.centeredBuckets(0, 1));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> navigation.navigate(TimeViewport.full(new TimeWindow(0, 50))));
    assertThat(navigation.viewport().window())
        .isEqualTo(new TimeWindow(Long.MIN_VALUE + 86, Long.MIN_VALUE + 100));
    var high = TimeViewport.full(new TimeWindow(Long.MAX_VALUE - 50, Long.MAX_VALUE));
    assertThat(high.centeredBuckets(Long.MAX_VALUE, 2).window().start())
        .isEqualTo(Long.MAX_VALUE - 1);
  }
}
