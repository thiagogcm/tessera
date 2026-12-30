package dev.nthings.tessera.asset;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/// One cache entry per source and output width. A different page layout changes the HTML sizes
/// attribute without changing the encoded pixels.
final class ImageCache {
  // No valid encoded JPEG or PNG can be empty. An incomplete entry is also a miss.
  static final byte[] MISS = new byte[0];

  private final Path directory;
  private final String prefix;

  ImageCache(Path directory, byte[] source, String format) throws IOException {
    this.directory = Files.createDirectories(directory);
    // Bump the transform version when the resampling method or encoder settings change.
    var version =
        "v1:" + format + ":" + Runtime.version() + ":" + System.getProperty("java.vendor");
    var digest = sha256();
    digest.update(version.getBytes(StandardCharsets.UTF_8));
    prefix = HexFormat.of().formatHex(digest.digest(source));
  }

  static String fingerprint(byte[] encoded) {
    return HexFormat.of().formatHex(sha256().digest(encoded), 0, 12);
  }

  private static MessageDigest sha256() {
    try {
      return MessageDigest.getInstance("SHA-256");
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  private Path file(int width) {
    return directory.resolve(prefix + "-" + width);
  }

  byte[] read(int width) throws IOException {
    try (var input = Files.newInputStream(file(width))) {
      var expected = input.readNBytes(32);
      var bytes = input.readAllBytes();
      return MessageDigest.isEqual(expected, sha256().digest(bytes)) ? bytes : MISS;
    } catch (NoSuchFileException missing) {
      return MISS;
    }
  }

  void write(int width, byte[] bytes) throws IOException {
    var temp = Files.createTempFile(directory, "image-", ".tmp");
    try {
      try (var output = Files.newOutputStream(temp)) {
        output.write(sha256().digest(bytes));
        output.write(bytes);
      }
      try {
        Files.move(
            temp, file(width), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
      } catch (AtomicMoveNotSupportedException unsupported) {
        Files.move(temp, file(width), StandardCopyOption.REPLACE_EXISTING);
      }
    } finally {
      Files.deleteIfExists(temp);
    }
  }
}
