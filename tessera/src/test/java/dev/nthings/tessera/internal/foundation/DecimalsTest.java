package dev.nthings.tessera.internal.foundation;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Random;
import org.junit.jupiter.api.Test;

class DecimalsTest {
  @Test
  void pathCoordinatesUseTheSameHalfEvenRoundingAsAllOtherAttributes() {
    for (double n :
        new double[] {
          0,
          -0.0,
          Double.MIN_VALUE,
          Double.MAX_VALUE,
          -1e16,
          .0005,
          1.0625,
          -.1255,
          3.0005,
          2.6755,
          17.509,
          -4.01,
          340,
          0x1.0p52 / 1000
        }) {
      check(n);
    }
    var random = new Random(14);
    for (int i = 0; i < 1500; i++) {
      check(random.nextDouble(-5000, 5000));
      double half = (random.nextInt(-50000, 50000) + .5) / 1000;
      check(half);
      check(Math.nextUp(half));
      check(Math.nextDown(half));
    }
  }

  private static void check(double n) {
    var expected =
        new BigDecimal(n).setScale(3, RoundingMode.HALF_EVEN).stripTrailingZeros().toPlainString();
    var out = new StringBuilder("M");
    Decimals.append(out, n);
    assertThat(out.toString()).as("coordinate %s", n).isEqualTo("M" + expected);
    assertThat(Decimals.format(n)).isEqualTo(expected);
  }
}
