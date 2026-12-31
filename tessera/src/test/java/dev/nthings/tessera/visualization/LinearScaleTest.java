package dev.nthings.tessera.visualization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;

class LinearScaleTest {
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
}
