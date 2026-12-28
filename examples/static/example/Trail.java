package example;

import static dev.nthings.tessera.core.Elements.h1;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.components.Breadcrumbs;
import dev.nthings.tessera.components.Link;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.css.CssContent;
import dev.nthings.tessera.page.PageDocument;
import java.util.List;

public class Trail {
  public static void main(String[] args) {
    var trail =
        Breadcrumbs.of(List.of(new Link("/", "Home"), new Link("/guide", "Guide")))
            .scopeStyles(s ->
                s.part(Breadcrumbs.SEPARATOR, mark -> mark.content(CssContent.decorative("›")))
                    .part(Breadcrumbs.CURRENT, link -> link.fontWeight(700)));

    var page =
        Compiler.forPage().compile(PageDocument.of("Guide", Elements.main(trail, h1("Guide"))));
    assert page.html().contains("aria-current=\"page\"");
    assert page.css().contains("›");
  }
}
