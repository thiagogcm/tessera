package example;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.h1;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;

public class Site {
  public static void main(String[] args) {
    var home = PageDocument.of("Home", Elements.main(h1("Home"), a("/guide").text("Guide")));
    var guide = PageDocument.of("Guide", Elements.main(h1("Guide"), a("/").text("Home")));
    var routes = SiteDefinition.of(SiteRoute.of("/", home), SiteRoute.of("/guide", guide));

    var site = Compiler.forSite().compile(routes);
    assert site.page("/").html().contains("href=\"/guide\"");
    assert site.page("/guide").html().contains("href=\"/\"");
  }
}
