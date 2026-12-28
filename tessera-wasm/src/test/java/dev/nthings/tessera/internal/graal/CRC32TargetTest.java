package dev.nthings.tessera.internal.graal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.nio.ByteBuffer;
import java.util.Random;
import java.util.zip.CRC32;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/// The replacement of `CRC32` against the original, which a JVM still has.
@DisplayName("CRC-32 in an image")
class CRC32TargetTest {
  private static final byte[] BYTES = new byte[1000];

  static {
    new Random(1).nextBytes(BYTES);
  }

  private final CRC32 original = new CRC32();
  private final CRC32Target target = new CRC32Target();

  @Test
  @DisplayName("bytes added in any way have the checksum of the original")
  void agreesWithTheOriginal() {
    original.update(-1);
    target.update(-1);
    assertAgreement();

    original.update(BYTES, 10, 300);
    target.update(BYTES, 10, 300);
    assertAgreement();

    var expected = ByteBuffer.wrap(BYTES, 300, 500).asReadOnlyBuffer();
    var actual = expected.duplicate();
    original.update(expected);
    target.update(actual);
    assertAgreement();
    assertThat(actual).isEqualTo(expected);
  }

  @ParameterizedTest
  @CsvSource({"-1, 1", "0, -1", "1000, 1", "1, 1000", "2147483647, 2147483647"})
  @DisplayName("a range outside the array is refused, and leaves the checksum as it was")
  void refusesARangeOutsideTheArray(int offset, int length) {
    assertThatExceptionOfType(ArrayIndexOutOfBoundsException.class)
        .isThrownBy(() -> target.update(BYTES, offset, length));
    assertAgreement();
  }

  private void assertAgreement() {
    assertThat(Integer.toUnsignedLong(target.crc)).isEqualTo(original.getValue());
  }
}
