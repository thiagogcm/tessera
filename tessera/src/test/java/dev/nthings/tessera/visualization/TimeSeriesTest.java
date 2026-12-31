package dev.nthings.tessera.visualization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

class TimeSeriesTest {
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
  void observationLookupRespectsGapsAndEpochPrecision() {
    long end = Long.MAX_VALUE;
    var a = new Sample<>(end - 4, "a");
    var b = new Sample<>(end, "b");
    var list = new ArrayList<>(List.of(a, b));
    var all = new TimeSeries<>(new TimeWindow(end - 5, end), list);
    list.clear();
    assertThat(all.step(a.time(), 1)).contains(b);
    assertThat(all.step(b.time(), -1)).contains(a);
    assertThat(all.step(b.time(), 1)).isEmpty();
    assertThat(all.step(a.time(), -1)).isEmpty();
    assertThat(all.slice(new TimeWindow(end - 3, end - 1)).samples()).isEmpty();
    assertThat(all.slice(new TimeWindow(end - 1, end)).samples()).containsExactly(b);
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new TimeSeries<>(all.window(), List.of(a, a)));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new TimeSeries<>(all.window(), List.of(b, a)));
    assertThatIllegalArgumentException().isThrownBy(() -> all.slice(new TimeWindow(0, 2)));
  }

  @Test
  void lookupsMatchAScanOfTheReports() {
    for (var seed = 0; seed < 300; seed++) {
      var random = new Random(seed);
      var origin = random.nextBoolean() ? Long.MIN_VALUE : Long.MAX_VALUE - 20;
      var window = new TimeWindow(origin, origin + 20);
      var samples =
          LongStream.rangeClosed(0, 20)
              .filter(_ -> random.nextInt(4) == 0)
              .mapToObj(offset -> new Sample<>(origin + offset, offset))
              .toList();
      var series = new TimeSeries<>(window, samples);
      for (var offset = 0; offset <= 20; offset++) {
        var time = origin + offset;
        var before = samples.stream().filter(s -> s.time() < time).reduce((_, last) -> last);
        var after = samples.stream().filter(s -> s.time() > time).findFirst();
        var exact = samples.stream().filter(s -> s.time() == time).findFirst();
        assertThat(series.at(time)).isEqualTo(exact);
        assertThat(series.step(time, -1)).isEqualTo(before);
        assertThat(series.step(time, 1)).isEqualTo(after);
        if (offset < 20) {
          assertThat(series.slice(new TimeWindow(time, origin + 20)).samples())
              .isEqualTo(samples.stream().filter(s -> s.time() >= time).toList());
        }
      }
    }
  }
}
