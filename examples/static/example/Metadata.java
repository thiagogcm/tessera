package example;

import static dev.nthings.tessera.core.Elements.h1;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.SearchMetadata;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;

public class Metadata {
  public static void main(String[] args) {
    var page = PageDocument.of("Install", Elements.main(h1("Install")));
    var defaults = SearchMetadata.of("Install");
    var search = defaults.withCategory("Guides").withDescription("Set up Tessera");
    var route = SiteRoute.of("/install", page).withSearch(search);

    var site = Compiler.forSite().compile(SiteDefinition.of(route));
    assert defaults.category() == null;
    assert site.searchIndexJson().contains("Guides");
    assert site.searchIndexJson().contains("Set up Tessera");
  }
}
