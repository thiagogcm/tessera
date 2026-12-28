package example;

import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.core.Elements.p;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.components.Section;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.components.TableOfContents;
import dev.nthings.tessera.page.PageDocument;

public class Outline {
  public static void main(String[] args) {
    var body =
        DocumentElement.of(Elements.main(h1("Guide")))
            .child(TableOfContents.of("On this page").initiallyCollapsed())
            .child(Section.of("install", "Install").child(p("Install the library.")))
            .child(Section.of("run", "Run").child(p("Start the application.")));

    var page = Compiler.forPage().compile(PageDocument.of("Guide", body));
    var html = page.html();
    assert html.contains("aria-label=\"On this page\"");
    assert html.contains("<details") && !html.matches("(?s).*<details[^>]*\\sopen\\b.*");
    assert html.contains("href=\"#install\"") && html.contains("href=\"#run\"");
  }
}
