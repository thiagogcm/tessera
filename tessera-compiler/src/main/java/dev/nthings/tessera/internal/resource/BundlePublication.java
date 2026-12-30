package dev.nthings.tessera.internal.resource;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.asset.OutputMode;
import dev.nthings.tessera.asset.OutputPath;
import dev.nthings.tessera.compiler.PublicationSizes.Bundle;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.document.WasmActivation;
import dev.nthings.tessera.document.WasmBundle;
import dev.nthings.tessera.internal.css.StyleSheet;
import dev.nthings.tessera.internal.document.Integrity;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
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
  private record Entry(
      WasmBundle bundle,
      Map<String, String> attributes,
      Asset launcher,
      Asset image,
      Map<String, String> resources) {}

  private final String base;
  private final File bootstrap;
  private final boolean inline;
  private final Map<String, Entry> entries = new ConcurrentHashMap<>();

  private final boolean sources;

  public boolean sources() {
    return sources;
  }

  public BundlePublication(OutputMode output, boolean sources) {
    this.sources = sources;
    inline = output instanceof OutputMode.Inline;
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

  /// One page's hosts in document order. The browser groups by the published pair, so even entries
  /// sharing both files observe the same first trigger.
  public final class Mounts {
    private final Map<String, Entry> mounted = new LinkedHashMap<>();
    private final Map<List<OutputPath>, EnumSet<WasmActivation>> triggers = new LinkedHashMap<>();
    private final Map<OutputPath, Asset> assets = new LinkedHashMap<>();

    public Map<String, String> mount(WasmBundle bundle, WasmActivation activation) {
      var entry = entries.computeIfAbsent(bundle.entry(), _ -> publish(bundle));
      if (!entry.bundle().equals(bundle)) {
        throw new IllegalArgumentException(
            "Conflicting definitions of Web Image entry " + bundle.entry());
      }
      if (mounted.putIfAbsent(bundle.entry(), entry) == null) {
        for (var asset : List.of(bootstrap.asset(), entry.launcher(), entry.image())) {
          assets.putIfAbsent(asset.path(), asset);
        }
      }
      triggers
          .computeIfAbsent(pair(entry), _ -> EnumSet.noneOf(WasmActivation.class))
          .add(activation);
      return entry.attributes();
    }

    private static List<OutputPath> pair(Entry entry) {
      return List.of(entry.launcher().path(), entry.image().path());
    }

    public @Nullable File script() {
      return mounted.isEmpty() ? null : bootstrap;
    }

    public List<Asset> generated() {
      return List.copyOf(assets.values());
    }

    public List<Asset> dependencies() {
      return mounted.values().stream()
          .flatMap(entry -> entry.bundle().dependencies().values().stream())
          .toList();
    }

    public List<Bundle> manifest(@Nullable String page) {
      return mounted.values().stream()
          .map(entry -> {
            var activation = java.util.Objects.requireNonNull(triggers.get(pair(entry)));
            var bundle = entry.bundle();
            return new Bundle(
                page,
                bundle.entry(),
                entry.resources(),
                inline ? 0 : bundle.activationBytes(),
                activation.contains(WasmActivation.LOAD)
                    ? List.of(WasmActivation.LOAD)
                    : List.copyOf(activation));
          })
          .toList();
    }
  }

  private Entry publish(WasmBundle bundle) {
    if (inline && !bundle.dependencies().isEmpty()) {
      throw new IllegalArgumentException("Activation dependencies require external output");
    }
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
    var paths = new LinkedHashMap<String, String>();
    paths.put("bootstrap", bootstrap.asset().path().value());
    var prefix = bundle.entry() + ".";
    paths.put(prefix + "launcher", launcher.asset().path().value());
    paths.put(prefix + "image", image.asset().path().value());
    bundle.dependencies().forEach((name, file) -> paths.put(prefix + name, file.path().value()));
    return new Entry(
        bundle, Collections.unmodifiableMap(attributes), launcher.asset(), image.asset(), paths);
  }

  private File file(byte[] content, String integrity, String extension) {
    var digest = Base64.getDecoder().decode(integrity.substring("sha384-".length()));
    var path = base + "/wasm/" + HexFormat.of().formatHex(digest) + extension;
    return new File(Asset.of(path, content), integrity);
  }
}
