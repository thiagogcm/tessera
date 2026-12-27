package dev.nthings.tessera.astrohomepage;

import dev.nthings.tessera.compiler.Asset;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.compiler.PageDocument;
import dev.nthings.tessera.compiler.SiteDefinition;
import dev.nthings.tessera.compiler.SiteRoute;
import dev.nthings.tessera.compiler.SiteWriter;
import java.nio.file.Path;

/// Compiles the Astro marketing homepage into a static directory.
public final class AstroHomepageSite {
  private AstroHomepageSite() {}

  public static void main(String[] args) {
    var output = Path.of("target/site");
    var resources = Path.of("src/main/resources");
    for (var i = 0; i < args.length; i++) {
      switch (args[i]) {
        case "--output" -> output = Path.of(args[++i]);
        case "--resources" -> resources = Path.of(args[++i]);
        default -> throw new IllegalArgumentException("Unknown argument: " + args[i]);
      }
    }
    var assets = new SiteAssets(resources.toAbsolutePath());
    var ui = new Ui(assets.resources());
    var chrome = new Chrome(ui);
    var page =
        PageDocument.of("Astro", new HomePage(ui, chrome))
            .withDescription(
                "Astro builds fast content sites, powerful web applications, dynamic server APIs,"
                    + " and everything in-between.");
    var site =
        SiteDefinition.of(SiteRoute.of("/", page))
            .withIcon(
                Asset.file(
                    "/assets/favicon.svg",
                    resources.toAbsolutePath().resolve("assets/favicon.svg")))
            .withFonts(assets.fonts())
            .withAssets(assets.files());
    SiteWriter.writeToDirectory(
        Compiler.forSite()
            .withTheme(Palette.theme())
            .withDocumentStyles(Palette::documentStyles)
            .compile(site),
        output.toAbsolutePath());
    System.out.println("Wrote Astro homepage to " + output.toAbsolutePath());
  }
}
