package dev.nthings.tessera.internal.resource;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.asset.OutputMode;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.document.WasmBundle;
import dev.nthings.tessera.internal.css.StyleSheet;
import dev.nthings.tessera.internal.document.Integrity;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.Nullable;

/// Resolves one compilation's bundle resources to immutable URLs. External output publishes each
/// one at its URL; inline output embeds it in the document under that name.
public final class BundlePublication {
  /// The policy of an inline page that runs code: every script, style and bundle resource comes
  /// from the document itself, as inline text or as the `data:` and `blob:` URLs made from it.
  public static final String INLINE_CSP =
      "default-src 'self'; script-src 'unsafe-inline' 'wasm-unsafe-eval' data: blob:;"
          + " style-src 'unsafe-inline'; img-src 'self' data: blob:; font-src 'self' data:;"
          + " connect-src 'self' data: blob:; object-src 'none'";

  /// Marks a mount host; the bootstrap module starts every element carrying it.
  public static final String MOUNT_ATTRIBUTE = "data-tessera-bundle";

  public static final String START_ATTRIBUTE = "data-tessera-start";

  private static final byte[] BOOTSTRAP =
      PageScript.fromResource("wasm-bootstrap", BundlePublication.class, "wasm-bootstrap.js")
          .module()
          .getBytes(StandardCharsets.UTF_8);

  public record File(Asset asset, String integrity) {}

  /// The published files of one bundle, and the attributes with which a mount host names them.
  public record Entry(Map<String, String> attributes, Asset launcher, Asset image) {}

  private final String base;
  private final File bootstrap;
  private final Map<WasmBundle, Entry> entries = new ConcurrentHashMap<>();

  private final boolean sources;

  public boolean sources() {
    return sources;
  }

  public BundlePublication(OutputMode output, boolean sources) {
    this.sources = sources;
    base =
        switch (output) {
          case OutputMode.External external -> external.assetBase();
          // Names the embedded resource; nothing is published there.
          case OutputMode.Inline() -> "";
        };
    bootstrap = file(BOOTSTRAP, Integrity.of("SHA-384", BOOTSTRAP), ".js");
  }

  /// The policy of an external page with a bundle, which allows the page transition rule and the
  /// page's `importMap`, if any, by hash.
  public static String policy(@Nullable String importMap) {
    return "default-src 'self'; script-src 'self'"
        + (importMap == null ? "" : hashSource(importMap))
        + " 'wasm-unsafe-eval'; style-src 'self'"
        + hashSource(StyleSheet.PAGE_TRANSITION)
        + "; object-src 'none'";
  }

  /// The policy source, after a space, that allows inline `text`.
  private static String hashSource(String text) {
    return " '" + Integrity.of("SHA-256", text.getBytes(StandardCharsets.UTF_8)) + "'";
  }

  /// The bootstrap module every page with a mount shares.
  public File bootstrap() {
    return bootstrap;
  }

  public Entry entry(WasmBundle bundle) {
    return entries.computeIfAbsent(bundle, this::publish);
  }

  private Entry publish(WasmBundle bundle) {
    if (!sources && bundle.includesSources()) {
      throw new IllegalArgumentException(
          "Cannot publish a Web Image containing Java source locations. Rebuild the release image or use withSources(true) for local development.");
    }
    var launcher = file(bundle.launcher(), bundle.launcherIntegrity(), ".js");
    var image = file(bundle.image(), bundle.imageIntegrity(), ".wasm");
    var attributes = new LinkedHashMap<String, String>();
    attributes.put(MOUNT_ATTRIBUTE, "");
    attributes.put("data-tessera-entry", launcher.asset().path().value());
    attributes.put("data-tessera-integrity", launcher.integrity());
    attributes.put("data-tessera-image", image.asset().path().value());
    attributes.put("data-tessera-image-integrity", image.integrity());
    attributes.put("data-tessera-image-size", Integer.toString(image.asset().byteLength()));
    return new Entry(Collections.unmodifiableMap(attributes), launcher.asset(), image.asset());
  }

  private File file(byte[] content, String integrity, String extension) {
    var digest = Base64.getDecoder().decode(integrity.substring("sha384-".length()));
    var path = base + "/wasm/" + HexFormat.of().formatHex(digest) + extension;
    return new File(Asset.of(path, content), integrity);
  }
}
