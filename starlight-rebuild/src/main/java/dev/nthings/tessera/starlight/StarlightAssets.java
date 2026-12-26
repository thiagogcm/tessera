package dev.nthings.tessera.starlight;

import dev.nthings.tessera.compiler.Asset;
import dev.nthings.tessera.document.Documents;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/// Classpath assets published with the rebuilt Starlight site.
final class StarlightAssets {

  static final String FAVICON = "/assets/favicon.svg";
  static final String LOGO_DARK = "/assets/logo-dark.svg";
  static final String LOGO_LIGHT = "/assets/logo-light.svg";
  static final String HERO = "/assets/hero-star.webp";
  static final String OG = "/assets/og.jpg";
  static final String ASTRO = "/assets/astro-wordmark.svg";

  private StarlightAssets() {}

  static List<Asset> all() {
    var assets = new ArrayList<Asset>();
    assets.add(bytes(LOGO_DARK, "assets/logo-dark.svg"));
    assets.add(bytes(LOGO_LIGHT, "assets/logo-light.svg"));
    assets.add(bytes(HERO, "assets/hero-star.webp"));
    assets.add(bytes(OG, "assets/og.jpg"));
    assets.add(bytes(ASTRO, "assets/astro-wordmark.svg"));
    for (var avatar : StarlightHome.AVATARS) {
      assets.add(bytes("/assets/avatars/" + avatar.file(), "assets/avatars/" + avatar.file()));
    }
    for (var logo : StarlightHome.LOGOS) {
      assets.add(bytes("/assets/logos/" + logo.file(), "assets/logos/" + logo.file()));
    }
    for (var icon : List.of("open-book", "rocket", "document", "puzzle")) {
      assets.add(bytes("/assets/icons/" + icon + ".svg", "assets/icons/" + icon + ".svg"));
    }
    return List.copyOf(assets);
  }

  static String text(String resource) {
    return new String(bytesOf(resource), StandardCharsets.UTF_8);
  }

  static dev.nthings.tessera.core.DocumentContent svg(String resource) {
    return Documents.rawHtml(text(resource));
  }

  private static Asset bytes(String path, String resource) {
    return Asset.of(path, bytesOf(resource));
  }

  static byte[] bytesOfFavicon() {
    return bytesOf("assets/favicon.svg");
  }

  private static byte[] bytesOf(String resource) {
    try (var in = StarlightAssets.class.getClassLoader().getResourceAsStream(resource)) {
      if (in == null) {
        throw new IllegalStateException("Missing classpath resource " + resource);
      }
      return in.readAllBytes();
    } catch (IOException e) {
      throw new UncheckedIOException("Cannot read " + resource, e);
    }
  }
}
