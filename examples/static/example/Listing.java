package example;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.css.CssLength.px;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.components.CodeBlock;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.components.CodeControls;
import dev.nthings.tessera.page.PageDocument;

public class Listing {
  public static void main(String[] args) {
    var listing =
        CodeBlock.of("run();\r\n\r\n \r\nfinish();\r\n")
            .filename("Task.java")
            .language("java")
            .annotate(0, 3, a("/run/"))
            .scopeStyles(s -> s.part(CodeBlock.TOOLBAR, bar -> bar.gap(px(12))));
    var controls = CodeControls.of(listing).copyButton().wrapButton().separateToolbar();
    var body = DocumentElement.of(Elements.main(h1("Task")), controls);
    var result = Compiler.forPage().compile(PageDocument.of("Task", body));
    assert listing.source().equals("run();\n\n \nfinish();\n");
    assert result.html().contains("aria-pressed=\"false\"");
    assert result.css().contains("gap:12px");
  }
}
