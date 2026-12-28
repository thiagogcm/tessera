package example;

import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.core.Elements.p;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.components.Section;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.components.TableOfContents;
import dev.nthings.tessera.page.PageDocument;

public class Outline {
  public static void main(String[] args) {
    var body =
        DocumentElement.of(Elements.main(h1("Guide")))
            .child(
                TableOfContents.of("On this page")
                    .initiallyCollapsed()
                    .scopeStyles(s ->
                        s.part(TableOfContents.DISCLOSURE, box -> box.border(Border.none()))
                            .part(
                                TableOfContents.SUMMARY, label -> label.fontSize(CssLength.px(15)))
                            .part(TableOfContents.CHEVRON, icon -> icon.opacity(0.5))
                            .part(TableOfContents.OPEN_CHEVRON, icon -> icon.opacity(1))))
            .child(Section.of("install", "Install").child(p("Install the library.")))
            .child(Section.of("run", "Run").child(p("Start the application.")));

    var page = Compiler.forPage().compile(PageDocument.of("Guide", body));
    assert page.css().contains("font-size:15px");
    var html = page.html();
    assert html.contains("aria-label=\"On this page\"");
    assert html.contains("<details") && !html.matches("(?s).*<details[^>]*\\sopen\\b.*");
    assert html.contains("href=\"#install\"") && html.contains("href=\"#run\"");
  }
}
