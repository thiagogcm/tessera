package dev.nthings.tessera.astrohomepage;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.image.ImageVariants;
import dev.nthings.tessera.components.Image;
import dev.nthings.tessera.site.FontFace;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/// Collect the page's files and generate the responsive sources before document expansion.
final class SiteAssets {
  private static final Path CACHE = Path.of("target/image-cache");
  private static final String THEME_SIZES =
      "auto, (min-width: 80rem) 390px, (min-width: 64rem) 31vw, (min-width: 48rem) 46vw, 95vw";

  private final Path resources;
  private final List<Asset> files = new ArrayList<>();
  private final Map<String, ImageVariants> previews = new HashMap<>();

  SiteAssets(Path resources) {
    this.resources = resources;
    try (var walk = Files.walk(resources.resolve("assets"))) {
      walk.filter(Files::isRegularFile).sorted().forEach(this::add);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private void add(Path path) {
    var name = resources.relativize(path).toString().replace('\\', '/');
    if (name.equals("assets/favicon.svg")) {
      return;
    }
    var source = Asset.file("/" + name, path);
    ImageVariants variants;
    if (name.startsWith("assets/themes/") && name.endsWith(".png")) {
      variants = ImageVariants.cached(CACHE, source, THEME_SIZES, 400, 640, 864, 1296);
    } else if (name.equals("assets/astro-cap.png")) {
      variants = ImageVariants.cached(CACHE, source, "auto, 12rem", 192, 384, 452);
    } else if (name.equals("assets/hero-background.png")) {
      // This decorative, fixed-size layer is blurred by 12 CSS pixels even on a narrow screen.
      variants = ImageVariants.cached(CACHE, source, "2353px", 1176);
    } else {
      files.add(source);
      return;
    }
    previews.put(name, variants);
    files.addAll(variants.assets());
  }

  Image preview(String file, String alt) {
    // The catalog supplies Darkrise as WebP. Keep its original encoding.
    if (file.equals("themes/darkrise.webp")) {
      return Image.of("/assets/" + file, alt).dimensions(864, 548);
    }
    var variants = previews.get("assets/" + file);
    if (variants == null) {
      throw new IllegalArgumentException("Missing preview: " + file);
    }
    return variants.image(alt);
  }

  List<FontFace> fonts() {
    var display = font("Obviously");
    var text = font("Inter");
    return List.of(
        FontFace.of("Obviously", display).withWeight(290, 475).withPreload(display),
        FontFace.of("Inter", text).withWeight(200, 600).withPreload(text),
        FontFace.of("MDIO", font("MDIO")));
  }

  private Asset font(String name) {
    var file = "fonts/" + name + ".woff2";
    return Asset.file("/" + file, resources.resolve(file));
  }

  List<Asset> files() {
    return List.copyOf(files);
  }

  Path resources() {
    return resources;
  }
}
