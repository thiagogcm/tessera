package dev.nthings.tessera.internal.document;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.Locale;

/// Digests in the form that integrity attributes and policy sources share.
public final class Integrity {
  private Integrity() {}

  /// The `algorithm` digest of `content`, such as `sha384-<base64>` for `SHA-384`.
  public static String of(String algorithm, byte[] content) {
    try {
      return algorithm.replace("-", "").toLowerCase(Locale.ROOT)
          + "-"
          + Base64.getEncoder()
              .encodeToString(MessageDigest.getInstance(algorithm).digest(content));
    } catch (NoSuchAlgorithmException failure) {
      throw new IllegalStateException(algorithm + " is unavailable", failure);
    }
  }
}
