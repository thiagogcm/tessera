package dev.nthings.tessera.internal.foundation;

/// Measures text as UTF-8.
public final class Utf8 {
  private Utf8() {}

  /// The byte length of `text`, as `String.getBytes(UTF_8)` encodes it: an unpaired surrogate takes
  /// the one byte of its replacement. Allocates no copy of a multi-megabyte document.
  public static long length(String text) {
    long bytes = 0;
    for (int i = 0; i < text.length(); i++) {
      var c = text.charAt(i);
      if (c < 0x80) {
        bytes++;
      } else if (c < 0x800) {
        bytes += 2;
      } else if (!Character.isSurrogate(c)) {
        bytes += 3;
      } else if (i + 1 < text.length() && Character.isSurrogatePair(c, text.charAt(i + 1))) {
        bytes += 4;
        i++;
      } else {
        bytes++;
      }
    }
    return bytes;
  }
}
