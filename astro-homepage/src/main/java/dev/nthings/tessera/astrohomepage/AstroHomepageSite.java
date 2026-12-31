package dev.nthings.tessera.astrohomepage;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.compiler.SiteProject;
import dev.nthings.tessera.site.SiteRoute;
import java.net.URI;
import java.nio.file.Path;

/// Compiles the Astro marketing homepage into a static directory.
public final class AstroHomepageSite implements SiteProject {
  @Override
  public SiteDefinition definition() {
    var resources = Path.of("src/main/resources").toAbsolutePath();
    var assets = new SiteAssets(resources);
    var ui = new Ui(assets);
    var chrome = new Chrome(ui);
    var page =
        PageDocument.of("Astro", new HomePage(ui, chrome))
            .withDescription(
                "Astro builds fast content sites, powerful web applications, dynamic server APIs,"
                    + " and everything in-between.");
    var site = SiteDefinition.of(SiteRoute.of("/", page))
        .withIcon(Asset.file("/assets/favicon.svg", resources.resolve("assets/favicon.svg")))
        .withFonts(assets.fonts())
        .withAssets(assets.files());
    var url = System.getenv("RECONSTRUCTION_URL");
    return url == null ? site : site.withBaseUrl(URI.create(url));
  }

  @Override
  public Compiler compiler() {
    return Compiler.forSite()
        .withTheme(Palette.theme())
        .withDocumentStyles(Palette::documentStyles);
  }
}
