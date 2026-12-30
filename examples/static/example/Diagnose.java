package example;

import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.core.Elements.p;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.components.ContentTabs;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.diagnostic.ContentOrigin;
import dev.nthings.tessera.diagnostic.EditorialRule;
import dev.nthings.tessera.inspect.SourceTracking;
import dev.nthings.tessera.page.CompilationException;
import dev.nthings.tessera.page.PageDocument;

public class Diagnose {
  private static PageDocument page(ContentTabs tabs) {
    return PageDocument.of("Formats", Elements.main(h1("Formats"), tabs));
  }

  public static void main(String[] args) {
    var compiler = Compiler.forPage();
    try {
      SourceTracking.run(true, () -> compiler.compile(page(ContentTabs.of("Format"))));
      throw new AssertionError("Expected empty tabs to fail validation");
    } catch (CompilationException failure) {
      for (var diagnostic : failure.diagnostics()) {
        System.out.println(diagnostic.format());
      }
      var issue = failure.diagnostics().getFirst();
      assert issue.rule().equals("empty-content-tabs");
      assert issue.location().describe().contains("Diagnose.java");
      assert issue.fix().contains("tab(");
    }

    var repaired = ContentTabs.of("Format").tab("source", "Source", p("Java source"));
    var result = compiler.compile(page(repaired));
    assert result.html().contains("role=\"tabpanel\"");

    // Only headings imported from this source can skip a level.
    var archive = ContentOrigin.named("Archive");
    var heading = Elements.at(archive.at("guide.txt", 12, 1), () -> Elements.h3("Upgrade"));
    var guide = PageDocument.of("Guide", Elements.main(h1("Guide"), heading));
    var imported = compiler.withWarning(archive, EditorialRule.HEADING_LEVEL_SKIP).compile(guide);
    imported.warnings().forEach(warning -> System.out.println(warning.format()));
    assert imported.warnings().getFirst().location().source().line() == 12;
    assert imported.html().contains("Upgrade");
  }
}
