package example;

import static dev.nthings.tessera.core.Elements.h1;

import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.inspect.PageTree;
import dev.nthings.tessera.inspect.SourceTracking;
import dev.nthings.tessera.page.PageDocument;

public class Inspect {
  public static void main(String[] args) {
    var tree =
        SourceTracking.run(
            true, () -> PageTree.of(PageDocument.of("Guide", Elements.main(h1("Guide")))));

    System.out.print(tree.toText());
    var root = (PageTree.Tag) tree.body().getFirst();
    assert root.tag().equals("main");
    assert root.source() != null;
  }
}
