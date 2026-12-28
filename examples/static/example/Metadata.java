package example;

import static dev.nthings.tessera.core.Elements.h1;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.components.SearchPalette;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.SearchMetadata;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;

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
        DocumentElement.of(
            Elements.main(h1("Install"), palette.triggerButton()), Documents.deferred(palette));
    var page = PageDocument.of("Install", body);
    var defaults = SearchMetadata.of("Install");
    var search =
        defaults
            .withCategory("Guides")
            .withDescription("Set up Tessera")
            .withKeywords("setup", "quickstart");
    var route = SiteRoute.of("/install", page).withSearch(search);

    var site = Compiler.forSite().compile(SiteDefinition.of(route));
    assert site.searchIndexJson().contains("quickstart");
    assert defaults.category() == null;
    assert site.searchIndexJson().contains("Guides");
    assert site.searchIndexJson().contains("Set up Tessera");
  }
}
