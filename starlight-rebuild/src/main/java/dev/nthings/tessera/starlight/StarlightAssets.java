package dev.nthings.tessera.starlight;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.document.Documents;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/// Publish file-backed images once. Icons and partner wordmarks live inside the splash markup.
final class StarlightAssets {

  private static final Path RESOURCES = Path.of("src/main/resources");
  static final String LOGO_DARK = "/assets/logo-dark.svg";
  static final String LOGO_LIGHT = "/assets/logo-light.svg";
  static final String HERO = "/assets/hero-star.webp";
  static final String OG = "/assets/og.jpg";

  private StarlightAssets() {}

  static Asset file(String path) {
    return Asset.file(path, RESOURCES.resolve(path.substring(1)));
  }

  static List<Asset> all() {
    var assets = new ArrayList<Asset>();
    assets.add(file(LOGO_DARK));
    assets.add(file(LOGO_LIGHT));
    assets.add(file(HERO));
    assets.add(file(OG));
    for (var avatar : StarlightHome.AVATARS) {
      assets.add(file("/assets/avatars/" + avatar.file()));
    }
    return List.copyOf(assets);
  }

  static DocumentContent svg(String resource) {
    try {
      return Documents.rawHtml(Files.readString(RESOURCES.resolve(resource)));
    } catch (IOException e) {
      throw new UncheckedIOException("Cannot read " + resource, e);
    }
  }
}
