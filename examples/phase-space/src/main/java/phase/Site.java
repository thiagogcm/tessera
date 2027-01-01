package phase;

import static dev.nthings.tessera.core.Elements.*;

import module dev.nthings.tessera.compiler;
import module java.base;

import dev.nthings.tessera.compiler.Compiler;
import java.io.IOException;
import java.io.UncheckedIOException;

/// One source for the CLI site and for the self-contained file.
public final class Site implements SiteProject {
  private static String file(String name) {
    try {
      return Files.readString(Path.of(name));
    } catch (IOException ex) {
      throw new UncheckedIOException(ex);
    }
  }

  private static final String TITLE = "Phase Space · Tessera";

  private static DocumentComponent app() {
    var folder = Boolean.getBoolean("tessera.sources") ? "target/inspection" : "target";
    var bundle = GraalWebImage.read(Path.of(folder, "phase.twi"));
    var engine = GraalWebImage.read(Path.of(folder, "engine.twi"));
    return context -> {
      context.contributeWorker(engine.worker());
      return Documents.wasmMount(
          "studio",
          "phase",
          bundle,
          WasmActivation.LOAD,
          div(h1("Phase Space"), p("Starting the simulation…")).attr("class", "loader"));
    };
  }

  private static FontFace archivo() {
    return FontFace.of("Archivo", Asset.file("/archivo.woff2", Path.of("archivo.woff2")))
        .withWeight(100, 900);
  }

  private static Compiler style(Compiler compiler) {
    return compiler
        .withTheme(Theme.defaults().withColorScheme(ColorScheme.DARK))
        .withDocumentStyles(doc -> doc.stylesheet(file("studio.css")));
  }

  @Override
  public Compiler compiler() {
    return style(Compiler.forSite());
  }

  @Override
  public SiteDefinition definition() {
    return SiteDefinition.of(SiteRoute.of("/", TITLE, app())).withFonts(archivo());
  }

  public static void main(String[] args) throws IOException {
    var page = style(Compiler.forPage()).compile(PageDocument.of(TITLE, app()), archivo());
    Files.writeString(Path.of("target/Phase-Space.html"), page.html());
  }
}
