package example;

import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.core.Elements.p;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.components.ContentTabs;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.page.PageDocument;

public class Tabs {
  public static void main(String[] args) {
    var tabs =
        ContentTabs.of("Format")
            .scopeStyles(s -> s.part(ContentTabs.SELECTED_TAB, tab -> tab.fontWeight(700)))
            .tab("source", "Source", p("Java source"))
            .tab("output", "Output", p("Rendered HTML"));

    var page = PageDocument.of("Formats", Elements.main(h1("Formats"), tabs));
    var result = Compiler.forPage().compile(page);
    assert result.html().contains("role=\"tablist\"");
    assert result.css().replace(" ", "").contains("font-weight:700");
  }
}
