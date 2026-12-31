package example;

import module java.base;
import module dev.nthings.tessera.compiler;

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
    var inline = compiler.compile(document);
    var external = compiler.withOutputMode(OutputMode.external("/assets")).compile(document);
    System.out.println("Inline output\n" + inline.sizes().toText());
    System.out.println("External output\n" + external.sizes().toText());
    assert inline.assets().isEmpty();
    assert external.sizes().externalBytes() > 0;
  }
}
