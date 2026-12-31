package example;

import module dev.nthings.tessera.compiler;

import static dev.nthings.tessera.core.Elements.*;

public class Capture {
  public static void main(String[] args) {
    var label = span("Version");
    var host = div(label).title("Draft");
    var draft = host.copy().text(" A");

    host.title("Released").child(span(" 2"));
    var released = host.copy().text(" B");
    label.text(" number"); // Both copies still contain this child.

    var button = Button.of("Publish");
    var enabled = button.toTagElement();
    var disabled = button.disabled();

    var page =
        PageDocument.of(
            "Versions",
            Elements.main(h1("Versions")).children(draft, released, enabled, disabled));
    var html = Compiler.forPage().compile(page).html();
    assert html.contains("title=\"Draft\"><span>Version number</span> A</div>");
    assert html.contains("title=\"Released\"><span>Version number</span><span> 2</span> B</div>");
    assert html.indexOf(" disabled") > html.indexOf("Publish</button>");
  }
}
