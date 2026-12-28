package dev.nthings.tessera.internal.graal;

import com.oracle.svm.core.annotate.Alias;
import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import java.nio.ByteBuffer;
import java.util.zip.CRC32;

/// Computes a `CRC32` in Java. Web Image replaces the native methods behind these with ones that
/// throw, and those cannot be replaced again.
@TargetClass(CRC32.class)
final class CRC32Target {
  @Alias int crc;

  @Substitute
  public void update(int value) {
    crc = Crc32.add(crc, (byte) value);
  }

  @Substitute
  public void update(byte[] bytes, int offset, int length) {
    if (offset < 0 || length < 0 || length > bytes.length - offset) {
      throw new ArrayIndexOutOfBoundsException(
          "Range [%d, %d + %d) out of bounds for length %d"
              .formatted(offset, offset, length, bytes.length));
    }
    var sum = crc;
    for (var i = offset; i < offset + length; i++) {
      sum = Crc32.add(sum, bytes[i]);
    }
    crc = sum;
  }

  @Substitute
  public void update(ByteBuffer buffer) {
    var sum = crc;
    while (buffer.hasRemaining()) {
      sum = Crc32.add(sum, buffer.get());
    }
    crc = sum;
  }
}
