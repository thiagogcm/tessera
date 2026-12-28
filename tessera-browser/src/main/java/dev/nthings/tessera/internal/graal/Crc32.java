package dev.nthings.tessera.internal.graal;

/// The arithmetic of [CRC32Target], which cannot hold a table of its own.
final class Crc32 {
  private static final int POLYNOMIAL = 0xEDB88320;
  private static final int[] TABLE = new int[256];

  static {
    for (var value = 0; value < TABLE.length; value++) {
      var sum = value;
      for (var bit = 0; bit < 8; bit++) {
        sum = (sum & 1) == 0 ? sum >>> 1 : sum >>> 1 ^ POLYNOMIAL;
      }
      TABLE[value] = sum;
    }
  }

  private Crc32() {}

  /// The checksum of what `crc` covers, followed by `value`.
  static int add(int crc, byte value) {
    var sum = ~crc;
    return ~(TABLE[(sum ^ value) & 0xFF] ^ sum >>> 8);
  }
}
