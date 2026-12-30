package dev.nthings.tessera.document;

import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.DesignToken;
import dev.nthings.tessera.internal.document.Integrity;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/// An already built browser entry: a classic launcher script and its WebAssembly image. The
/// launcher exports `globalThis.GraalVM` with `Config` and `run(args, config)`, and reads the
/// verified image from `config.tesseraWasmBytes`. Use the Web Image build adapter for GraalVM
/// output.
public final class WasmBundle {
  /// The downloaded share of a bundle's image, from `0%` to `100%`, inside a host whose application
  /// is loading, and `0%` everywhere else. A fallback shows it as the size of a progress bar.
  public static final CssLength PROGRESS =
      new DesignToken.Length("tessera-progress", CssLength.pct(0));

  private final boolean includesSources;
  private final byte[] launcher;
  private final byte[] image;
  private final String launcherIntegrity;
  private final String imageIntegrity;

  /// Copies the UTF-8 `launcher` source and the `image`. Throws IllegalArgumentException unless
  /// `image` starts with a WebAssembly header.
  public WasmBundle(byte[] launcher, byte[] image) {
    if (!hasWasmHeader(image)) {
      throw new IllegalArgumentException("A bundle image needs a WebAssembly header");
    }
    this.launcher = launcher.clone();
    this.image = image.clone();
    // The source registry is emitted only by the instrumented launcher. Record this once
    // at import, even when the bundle is loaded asynchronously or kept between builds.
    includesSources =
        new String(this.launcher, StandardCharsets.UTF_8).contains("dev.nthings.tessera.sources");
    this.launcherIntegrity = Integrity.of("SHA-384", this.launcher);
    this.imageIntegrity = Integrity.of("SHA-384", this.image);
  }

  /// Whether the launcher registers Java locations for inspection.
  public boolean includesSources() {
    return includesSources;
  }

  /// A copy of the launcher source.
  public byte[] launcher() {
    return launcher.clone();
  }

  /// A copy of the WebAssembly image.
  public byte[] image() {
    return image.clone();
  }

  /// The SHA-384 integrity value of [#launcher()].
  public String launcherIntegrity() {
    return launcherIntegrity;
  }

  /// The SHA-384 integrity value of [#image()].
  public String imageIntegrity() {
    return imageIntegrity;
  }

  // Equal digests stand in for equal bytes, so comparing bundles never scans their images.
  @Override
  public boolean equals(@Nullable Object other) {
    return other instanceof WasmBundle bundle
        && launcherIntegrity.equals(bundle.launcherIntegrity)
        && imageIntegrity.equals(bundle.imageIntegrity);
  }

  @Override
  public int hashCode() {
    return Objects.hash(launcherIntegrity, imageIntegrity);
  }

  @Override
  public String toString() {
    return "WasmBundle[launcher=" + launcherIntegrity + ", image=" + imageIntegrity + "]";
  }

  private static boolean hasWasmHeader(byte[] bytes) {
    return bytes.length >= 8
        && bytes[0] == 0
        && bytes[1] == 'a'
        && bytes[2] == 's'
        && bytes[3] == 'm'
        && bytes[4] == 1
        && bytes[5] == 0
        && bytes[6] == 0
        && bytes[7] == 0;
  }
}
