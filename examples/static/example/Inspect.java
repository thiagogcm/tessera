package example;

import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.core.Elements.p;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.compiler.Inspector;
import dev.nthings.tessera.components.ContentTabs;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.document.DocumentComponent;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.inspect.BrowserStyleReport;
import dev.nthings.tessera.inspect.PageTree;
import dev.nthings.tessera.inspect.SourceTracking;
import dev.nthings.tessera.page.PageDocument;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class Inspect {
  private static PageDocument page() {
    var tabs =
        ContentTabs.of("Format")
            .tab("source", "Source", p("Java source"))
            .tab("output", "Output", p("Rendered HTML"))
            .scopeStyles(s -> s.part(ContentTabs.SELECTED_TAB, tab -> tab.fontWeight(700)));
    return PageDocument.of("Formats", Elements.main(h1("Formats"), tabs));
  }

  public static void main(String[] args) throws IOException {
    var compiler = Compiler.forPage();
    var inspector = Inspector.of(compiler);
    var tree = SourceTracking.run(true, () -> inspector.tree(page()));
    System.out.print(tree.toText());
    var root = (PageTree.Tag) tree.body().getFirst();
    assert root.tag().equals("main");
    assert root.source() != null;

    var report = inspector.styles(Inspect::page).forProperty("font-weight").toText();
    System.out.print(report);
    assert report.contains("Inspect.java") && report.contains("700");

    // Only the local inspection page includes this script. Keep it out of published pages.
    var document = page();
    DocumentComponent preview =
        context -> {
          context.contributeScript(
              PageScript.of(
                  "inspect-tab",
                  """
                  const inspect = (%s);
                  function show() {
                    const tab = document.querySelector('[role=tab][aria-selected=true]');
                    const result = inspect(tab, 'font-weight');
                    document.querySelector('output').textContent =
                      tab.textContent + ' · ' + result.property + ' = ' + result.computed;
                    console.log(result);
                  }
                  new MutationObserver(show).observe(document.querySelector('[role=tablist]'),
                    {subtree: true, attributeFilter: ['aria-selected']});
                  show();
                  """
                      .formatted(BrowserStyleReport.script())));
          return Documents.fragment(document.bodyRoot(), Elements.output());
        };
    var html = compiler.compile(PageDocument.of(document.title(), preview)).html();
    var file = Path.of("target", "inspect-example.html");
    Files.createDirectories(file.getParent());
    Files.writeString(file, html);
    System.out.println("Open " + file + " and switch tabs to see computed font weight.");
  }
}
