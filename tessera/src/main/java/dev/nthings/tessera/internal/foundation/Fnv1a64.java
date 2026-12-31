package dev.nthings.tessera.internal.foundation;

/// Compiler-facing: deterministic 64-bit FNV-1a hashing. Hashes are the same on every JVM run.
public final class Fnv1a64 {

  /// Compiler-facing: the FNV-1a 64-bit offset basis, the starting value of a hash.
  public static final long OFFSET_BASIS = 0xcbf29ce484222325L;

  private static final long PRIME = 0x100000001b3L;

  private Fnv1a64() {}

  /// Compiler-facing: folds the low byte of `value` into `hash`.
  public static long updateByte(long hash, int value) {
    return (hash ^ (value & 0xFFL)) * PRIME;
  }

  /// Compiler-facing: folds the four bytes of `value`, least significant first, into `hash`.
  public static long updateInt(long hash, int value) {
    var h = hash;
    for (var shift = 0; shift < 32; shift += 8) {
      h = updateByte(h, (value >>> shift) & 0xFF);
    }
    return h;
  }

  /// Compiler-facing: folds each UTF-16 code unit of `chars` into `hash`, low byte first.
  public static long updateChars(long hash, CharSequence chars) {
    var h = hash;
    for (int i = 0, len = chars.length(); i < len; i++) {
      var c = chars.charAt(i);
      h = updateByte(h, c & 0xFF);
      h = updateByte(h, (c >>> 8) & 0xFF);
    }
    return h;
  }

  /// Compiler-facing: folds the length of `text`, then its UTF-16 code units, into `hash`. The
  /// length prefix keeps consecutive texts apart, so `ab`, `c` and `a`, `bc` fold different hashes.
  public static long updateText(long hash, CharSequence text) {
    return updateChars(updateInt(hash, text.length()), text);
  }

  /// Compiler-facing: the unsigned base-36 form of `hash`, used in generated class names.
  public static String toBase36Hash(long hash) {
    if (hash >= 0) {
      return Long.toString(hash, 36);
    }
    // The JDK goes through BigInteger for the upper half of the unsigned range.
    return Long.toString(Long.divideUnsigned(hash, 36), 36)
        + Character.forDigit((int) Long.remainderUnsigned(hash, 36), 36);
  }
}
