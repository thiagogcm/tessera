package example;

import module dev.nthings.tessera.compiler;

import static dev.nthings.tessera.core.Elements.*;

public class Metadata {
  public static void main(String[] args) {
    var palette =
        SearchPalette.of()
            .index("/search-index.json")
            .item("Guides", "/install", "Install")
            .scopeStyles(s ->
                s.part(SearchPalette.AUTHORED_RESULT, link -> link.fontWeight(600))
                    .part(SearchPalette.INDEXED_RESULT, link -> link.fontWeight(500)));
    var body =
        Elements.main(h1("Install"), palette.triggerButton()).child(Documents.deferred(palette));
    var defaults = SearchMetadata.of("Install");
    var search =
        defaults
            .withCategory("Guides")
            .withDescription("Set up Tessera")
            .withKeywords("setup", "quickstart");
    var route = SiteRoute.of("/install", "Install", body).withSearch(search);

    var site = Compiler.forSite().compile(SiteDefinition.of(route));
    assert site.searchIndexJson().contains("quickstart");
    assert defaults.category() == null;
    assert site.searchIndexJson().contains("Guides");
    assert site.searchIndexJson().contains("Set up Tessera");
  }
}
