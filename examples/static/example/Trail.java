package example;

import module dev.nthings.tessera.compiler;

import static dev.nthings.tessera.core.Elements.*;

public class Trail {
  public static void main(String[] args) {
    var trail =
        Breadcrumbs.of(new Link("/", "Home"), new Link("/guide", "Guide"))
            .scopeStyles(s ->
                s.part(Breadcrumbs.SEPARATOR, mark -> mark.content(CssContent.decorative("›")))
                    .part(Breadcrumbs.CURRENT, link -> link.fontWeight(700)));

    var page =
        Compiler.forPage().compile(PageDocument.of("Guide", Elements.main(trail, h1("Guide"))));
    assert page.html().contains("aria-current=\"page\"");
    assert page.css().contains("›");
  }
}
