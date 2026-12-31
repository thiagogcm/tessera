package dev.nthings.tessera.visualization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class BandScaleTest {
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
}
