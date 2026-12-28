package example;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.document.Documents.deferred;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.components.Drawer;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.page.PageDocument;

public class Menu {
  public static void main(String[] args) {
    var drawer = Drawer.of("Navigation").body(a("/").text("Home"));
    var menu = drawer.triggerButton("Open menu");
    var body = DocumentElement.of(Elements.main(h1("Guide"), menu)).child(deferred(drawer));

    var html = Compiler.forPage().compile(PageDocument.of("Guide", body)).html();
    assert html.contains("command=\"show-modal\"");
    assert html.contains("commandfor=") && html.contains("<dialog");
  }
}
