package example;

import module dev.nthings.tessera.compiler;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.document.Documents.deferred;

public class Menu {
  public static void main(String[] args) {
    var drawer = Drawer.of("Navigation").body(a("/", "Home"));
    var menu = drawer.triggerButton("Open menu");
    var body = Elements.main(h1("Guide"), menu).child(deferred(drawer));

    var html = Compiler.forPage().compile(PageDocument.of("Guide", body)).html();
    assert html.contains("command=\"show-modal\"");
    assert html.contains("commandfor=") && html.contains("<dialog");
  }
}
