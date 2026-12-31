package dev.nthings.tessera.internal.foundation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class Fnv1a64Test {

  @ParameterizedTest
  @ValueSource(longs = {0, 35, 36, Long.MAX_VALUE, Long.MIN_VALUE, -1, -36, Fnv1a64.OFFSET_BASIS})
  void writesTheUnsignedBase36Form(long hash) {
    assertThat(Fnv1a64.toBase36Hash(hash)).isEqualTo(Long.toUnsignedString(hash, 36));
  }
}
