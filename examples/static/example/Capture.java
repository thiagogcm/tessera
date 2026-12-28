package example;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.core.Elements.span;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.components.Button;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.page.PageDocument;

public class Capture {
  public static void main(String[] args) {
    var label = span("Version");
    var host = div(label).title("Draft");
    var draft = DocumentElement.of(host).text(" A");

    host.title("Released").child(span(" 2"));
    var released = DocumentElement.of(host).text(" B");
    label.text(" number"); // Both wrappers still contain this child.

    var button = Button.of("Publish");
    var enabled = DocumentElement.of(button);
    var disabled = DocumentElement.of(button.disabled());

    var page =
        PageDocument.of(
            "Versions",
            DocumentElement.of(Elements.main(h1("Versions")))
                .children(draft, released, enabled, disabled));
    var html = Compiler.forPage().compile(page).html();
    assert html.contains("title=\"Draft\"><span>Version number</span> A</div>");
    assert html.contains("title=\"Released\"><span>Version number</span><span> 2</span> B</div>");
    assert html.indexOf(" disabled") > html.indexOf("Publish</button>");
  }
}
