package dev.nthings.tessera.authoring;

import static dev.nthings.tessera.core.Elements.*;
import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.compiler.Inspector;
import dev.nthings.tessera.diagnostic.SourceLocation;
import dev.nthings.tessera.inspect.PageTree;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.webimage.SourceOverlay;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SourceRecoveryTest {
  @Test
  void aRecoveredFailureDoesNotBecomeTheCallerOfTheNextRenderedCard(@TempDir Path work)
      throws Exception {
    var fixture = work.resolve("classes");
    var resource = Gallery.class.getName().replace('.', '/') + ".class";
    Files.createDirectories(fixture.resolve(resource).getParent());
    try (var input = Gallery.class.getResourceAsStream("/" + resource)) {
      Files.copy(input, fixture.resolve(resource));
    }
    var args = work.resolve("image.args");
    var java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
    var path =
        System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
    run(
        java,
        "-Dtessera.sources=true",
        "-cp",
        path,
        SourceOverlay.class.getName(),
        args.toString(),
        fixture.toString());
    run(java, "@" + args, Gallery.class.getName());
  }

  private static void run(String... args) throws Exception {
    var process = new ProcessBuilder(args).redirectErrorStream(true).start();
    var output =
        new String(
            process.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
    assertThat(process.waitFor()).as("%s", output).isZero();
  }

  // Run the same overlay that feeds native-image, on a class path isolated from this test JVM.
  public static class Gallery {
    static void validate(int quantity) {
      if (quantity < 0) {
        throw new IllegalArgumentException("Unavailable");
      }
    }

    static SourceLocation.CallSite card(int quantity) {
      String status;
      try {
        validate(quantity);
        status = "In stock";
      } catch (IllegalArgumentException unavailable) {
        status = unavailable.getMessage();
      }
      var cards = List.of(status).stream().map(label -> section().text(label)).toList();
      var tree =
          Inspector.of(Compiler.forPage())
              .tree(
                  PageDocument.of(
                      "Orders", dev.nthings.tessera.core.Elements.main(cards.getFirst())));
      var body = (PageTree.Tag) tree.body().getFirst();
      var item = (PageTree.Tag) body.children().getFirst();
      return item.source().provenance().caller();
    }

    public static void main(String[] args) {
      for (int quantity : List.of(1, -1, 2)) {
        var caller = card(quantity);
        if (!caller.member().equals("main")) {
          throw new AssertionError(caller);
        }
      }
    }
  }
}
