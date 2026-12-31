package dev.nthings.tessera.visualization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.List;
import org.junit.jupiter.api.Test;

class TimeWindowTest {
  @Test
  void removesEpochBeforeScaling() {
    long epoch = 1_800_000_000_000_000_000L;
    var window = new TimeWindow(epoch, epoch + 100);
    for (int i = 0; i <= 100; i++) {
      assertThat(window.timeAt(window.fraction(epoch + i))).isEqualTo(epoch + i);
    }
    assertThat(window.timeAt(-1)).isEqualTo(epoch);
    assertThat(window.timeAt(2)).isEqualTo(epoch + 100);
    assertThatIllegalArgumentException().isThrownBy(() -> window.timeAt(Double.NaN));
  }

  @Test
  void clipsWithoutInventingPoints() {
    var window = new TimeWindow(-5, 5);
    assertThat(window.clip(new Interval<>("left", -8, -2, 0))).contains(new TimeWindow.Mark(0, .3));
    assertThat(window.clip(new Interval<>("right", 0, 12, 0)))
        .contains(new TimeWindow.Mark(.5, .5));
    assertThat(window.clip(new Interval<>("all", -10, 9, 0))).contains(new TimeWindow.Mark(0, 1));
    assertThat(window.clip(new Interval<>("point", 5, 5, 0))).contains(new TimeWindow.Mark(1, 0));
    assertThat(window.clip(new Interval<>("before", -8, -5, 0))).isEmpty();
    assertThat(window.clip(new Interval<>("after", 6, 6, 0))).isEmpty();
  }

  @Test
  void validatesDurationsAndIdentity() {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new TimeWindow(1, 1))
        .withMessageContaining("positive duration");
    assertThatIllegalArgumentException().isThrownBy(() -> new TimeWindow(Long.MIN_VALUE, 0));
    assertThatIllegalArgumentException().isThrownBy(() -> new Interval<>("reverse", 2, 1, 0));
    assertThatIllegalArgumentException().isThrownBy(() -> new Interval<>(" ", 0, 1, 0));
    var build = new Interval<>("build", 1, 6, "Compile");
    var test = new Interval<>("test", 6, 10, "Test");
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new IntervalSeries<>(List.of(build, build)))
        .withMessageContaining("build");
    assertThat(new IntervalSeries<>(List.of(test, build)).find("build")).contains(build);
    assertThat(new IntervalSeries<>(List.of()).find("missing")).isEmpty();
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
}
