package dev.nthings.tessera.document;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.DesignToken;
import dev.nthings.tessera.internal.document.Integrity;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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

  private final String entry;
  private final Map<String, Asset> dependencies;
  private final boolean includesSources;
  private final byte[] launcher;
  private final byte[] image;
  private final String launcherIntegrity;
  private final String imageIntegrity;

  /// Copies the UTF-8 `launcher` source and the `image`. Throws IllegalArgumentException unless
  /// `image` starts with a WebAssembly header.
  public WasmBundle(String entry, byte[] launcher, byte[] image) {
    this.entry = checkedName(entry);
    dependencies = Map.of();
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

  private WasmBundle(WasmBundle source, Map<String, Asset> dependencies) {
    entry = source.entry;
    this.dependencies = Collections.unmodifiableMap(dependencies);
    includesSources = source.includesSources;
    launcher = source.launcher;
    image = source.image;
    launcherIntegrity = source.launcherIntegrity;
    imageIntegrity = source.imageIntegrity;
  }

  private static String checkedName(String name) {
    if (!name.matches("[a-zA-Z0-9][a-zA-Z0-9_-]*")) {
      throw new IllegalArgumentException("Invalid Web Image resource name " + name);
    }
    return name;
  }

  /// Stable name of the Web Image entry, independent of the content hashes.
  public String entry() {
    return entry;
  }

  /// Publishes a file fetched by the application on activation. The application controls when to
  /// request it. Use external output and a unique local name such as `index`. Names start with an
  /// ASCII letter or digit and may also contain underscores and hyphens.
  public WasmBundle withDependency(String name, Asset asset) {
    var files = new LinkedHashMap<>(dependencies);
    if (name.equals("launcher")
        || name.equals("image")
        || files.containsKey(checkedName(name))
        || files.values().stream().anyMatch(file -> file.path().equals(asset.path()))) {
      throw new IllegalArgumentException("Duplicate resource for " + entry + ": " + name);
    }
    files.put(name, Objects.requireNonNull(asset));
    return new WasmBundle(this, files);
  }

  /// Additional files by their entry-local name.
  public Map<String, Asset> dependencies() {
    return dependencies;
  }

  /// Publish this self-contained entry as a dedicated module worker under [#entry()]. Its main
  /// method installs the message handler before queued requests are delivered.
  public ScriptModule worker() {
    if (!dependencies.isEmpty()) {
      throw new IllegalStateException("A worker needs a self-contained Web Image");
    }
    var main =
        """
        import "./launcher.js";
        const config = new GraalVM.Config();
        const response=await fetch(new URL("./worker.wasm",import.meta.url));
        if(!response.ok) throw new Error("Worker image request failed with HTTP "+response.status);
        config.tesseraWasmBytes=await response.arrayBuffer();
        await GraalVM.run([],config);
        """;
    return ScriptModule.of(
        entry,
        "/worker.js",
        List.of(
            Asset.text("/worker.js", main),
            Asset.of("/launcher.js", launcher),
            Asset.of("/worker.wasm", image)));
  }

  /// Uncompressed file bytes for one activation, excluding the page's shared bootstrap.
  public long activationBytes() {
    return (long) launcher.length
        + image.length
        + dependencies.values().stream().mapToLong(Asset::byteLength).sum();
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
    return this == other
        || other instanceof WasmBundle bundle
            && entry.equals(bundle.entry)
            && dependencies.equals(bundle.dependencies)
            && launcherIntegrity.equals(bundle.launcherIntegrity)
            && imageIntegrity.equals(bundle.imageIntegrity);
  }

  @Override
  public int hashCode() {
    return Objects.hash(entry, launcherIntegrity, imageIntegrity, dependencies.keySet());
  }

  @Override
  public String toString() {
    return "WasmBundle[entry="
        + entry
        + ", launcher="
        + launcherIntegrity
        + ", image="
        + imageIntegrity
        + "]";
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
