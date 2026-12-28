package example;

import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.core.Elements.p;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.components.Section;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.components.DocLayout;
import dev.nthings.tessera.document.components.TableOfContents;
import dev.nthings.tessera.page.PageDocument;

public class Rail {
  public static void main(String[] args) {
    var outline =
        TableOfContents.of("In this guide")
            .levels(2, 3)
            .scopeStyles(s ->
                s.part(TableOfContents.linkAtLevel(3), link -> link.ps(CssLength.px(19)))
                    .part(TableOfContents.CURRENT, link -> link.underline()));
    var layout =
        DocLayout.of(
                Section.of("install", "Install").child(p("Install the library.")),
                Section.of("config", "Configuration").level(3).child(p("Choose a theme.")))
            .tableOfContents(outline);
    var body = DocumentElement.of(Elements.main(h1("Guide"))).child(layout);

    var page = Compiler.forPage().compile(PageDocument.of("Guide", body));
    assert page.html().contains("aria-label=\"In this guide\"");
    assert page.html().contains("href=\"#config\"");
    assert page.css().contains("padding-inline-start:19px");
  }
}
