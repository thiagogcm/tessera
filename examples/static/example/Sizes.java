package example;

import dev.nthings.tessera.asset.OutputMode;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.components.ColorSchemeToggle;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.document.GraalWebImage;
import dev.nthings.tessera.document.WasmActivation;
import dev.nthings.tessera.page.PageDocument;
import java.nio.file.Path;

public class Sizes {
  // Pass the launcher, image and view name to measure a local Web Image.
  private static PageDocument page(String[] args) {
    if (args.length == 0) {
      return PageDocument.of("Appearance", Elements.main(ColorSchemeToggle.of()));
    }
    var bundle = GraalWebImage.read("editor", Path.of(args[0]), Path.of(args[1]));
    return PageDocument.of(
        "Editor",
        Documents.wasmMount("editor", args[2], bundle, WasmActivation.PRESS, Documents.wasmStart("Edit")));
  }

  public static void main(String[] args) {
    var document = page(args);
    var compiler = Compiler.forPage();
    var inline = compiler.compileWithSizes(document);
    var external =
        compiler.withOutputMode(OutputMode.external("/assets")).compileWithSizes(document);
    System.out.println("Inline output\n" + inline.sizes().toText());
    System.out.println("External output\n" + external.sizes().toText());
    assert inline.output().assets().isEmpty();
    assert external.sizes().externalBytes() > 0;
  }
}
