package dev.nthings.tessera.astrohomepage;

import dev.nthings.tessera.compiler.Asset;
import dev.nthings.tessera.compiler.FontFace;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/// Fonts and static files published with the homepage.
final class SiteAssets {
  private final Path resources;

  SiteAssets(Path resources) {
    this.resources = resources;
  }

  List<FontFace> fonts() {
    return List.of(
        FontFace.of("Obviously", file("/fonts/Obviously.woff2", "fonts/Obviously.woff2"))
            .withWeight(100, 1000)
            .withStretch(50, 200)
            .withPreload(),
        FontFace.of("Inter", file("/fonts/Inter.woff2", "fonts/Inter.woff2"))
            .withWeight(300, 600)
            .withPreload(),
        FontFace.of("MDIO", file("/fonts/MDIO.woff2", "fonts/MDIO.woff2")));
  }

  List<Asset> files() {
    var assets = new ArrayList<Asset>();
    assets.add(Asset.file("/assets/astro-home.css", resources.resolve("assets/astro-home.css")));
    try (Stream<Path> walk = Files.walk(resources.resolve("assets"))) {
      walk.filter(Files::isRegularFile)
          .filter(path -> {
            var name = path.getFileName();
            return name != null
                && !name.toString().equals("favicon.svg")
                && !name.toString().equals("astro-home.css");
          })
          .forEach(path -> {
            var relative = resources.relativize(path).toString().replace('\\', '/');
            assets.add(Asset.file("/" + relative, path));
          });
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return assets;
  }

  Path resources() {
    return resources;
  }

  private Asset file(String published, String relative) {
    return Asset.file(published, resources.resolve(relative));
  }
}
