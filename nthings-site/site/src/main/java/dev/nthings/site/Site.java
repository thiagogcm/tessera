package dev.nthings.site;

import dev.nthings.site.content.Library;
import dev.nthings.site.design.Look;
import dev.nthings.site.lab.search.Related;
import dev.nthings.site.lab.search.SearchBench;
import dev.nthings.site.lab.search.SearchIndex;
import dev.nthings.site.ui.Reading;
import dev.nthings.site.ui.Shell;
import dev.nthings.site.ui.Symbols;
import dev.nthings.site.ui.Trial;
import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.asset.OutputMode;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.css.ScopeBlock;
import dev.nthings.tessera.document.GraalWebImage;
import dev.nthings.tessera.site.FontFace;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteProject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.zip.GZIPOutputStream;
import org.jspecify.annotations.Nullable;

/// Builds nthings.dev.
public final class Site implements SiteProject {
  @Override
  public SiteDefinition definition() {
    var local = System.getenv("NTHINGS_SOURCES");
    var images = Path.of("lab/target");
    // The images are large, so they are compressed while the projects are read.
    var labs =
        CompletableFuture.supplyAsync(
            () -> new Trial.Labs(lab(images, "adf"), lab(images, "otlp"), lab(images, "lucene")));
    try {
      var library =
          Library.read(
              Path.of("site/content"),
              Path.of("site/target/sources"),
              local == null ? null : Path.of(local));
      return definition(library, labs.join());
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  /// A browser image that `./mvnw -pl lab -Pwasm package` leaves in `directory`.
  private static Trial.Lab lab(Path directory, String name) {
    try {
      var bundle =
          GraalWebImage.read(directory.resolve(name + ".js"), directory.resolve(name + ".js.wasm"));
      return new Trial.Lab(bundle, compressed(bundle.image()) / 1e6);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static long compressed(byte[] bytes) throws IOException {
    var sink = new ByteArrayOutputStream();
    try (var gzip = new GZIPOutputStream(sink)) {
      gzip.write(bytes);
    }
    return sink.size();
  }

  /// Compile a first pass to feed search and related sections with the text of all pages.
  SiteDefinition definition(Library library, Trial.Labs labs) throws IOException {
    var entries = Entries.of(library, compiler().compile(pages(library, labs, null)));
    var related = new HashMap<String, List<Related>>();
    for (var project : library.projects()) {
      related.putAll(Related.of(Entries.docs(entries, project)));
    }
    return pages(library, labs, new Pages.Findings(SearchIndex.write(entries), related));
  }

  private static SiteDefinition pages(
      Library library, Trial.Labs labs, Pages.@Nullable Findings findings) throws IOException {
    var shell = new Shell(Pages.revision(library.revision(), null));
    var assets = new ArrayList<>(library.assets());
    for (String sky : List.of("aurora.webp", "aurora-small.webp", "dawn.webp")) {
      assets.add(resource(sky));
    }
    if (findings != null) {
      assets.add(Asset.of(SearchBench.INDEX, findings.index()));
    }
    return SiteDefinition.of(new Pages(library, shell, labs, findings).routes())
        .withBaseUrl(URI.create("https://nthings.dev"))
        .withAssets(assets)
        .withFonts(fonts())
        .withIcon(resource("favicon.svg"))
        .withDynamicRoutes("/api/confluence-adf.json");
  }

  @Override
  public Compiler compiler() {
    ScopeBlock base = Look::document;
    return Compiler.forSite()
        .withOutputMode(OutputMode.external("/assets", OutputMode.Stylesheets.ROUTE))
        .withTheme(Look.theme())
        .withDocumentStyles(
            base.andThen(Shell::document).andThen(Symbols::document).andThen(Reading::document));
  }

  private static List<FontFace> fonts() throws IOException {
    var regular = font("archivo");
    return List.of(
        FontFace.of(Look.SANS, regular)
            .withWeight(100, 900)
            .withStretch(62, 125)
            .withPreload(regular),
        FontFace.of(Look.SANS, font("archivo-italic")).withWeight(100, 900).withItalic(),
        FontFace.of(Look.MONO, font("martian-mono")).withWeight(100, 800).withStretch(75, 112.5));
  }

  private static Asset resource(String name) throws IOException {
    try (var file = Site.class.getResourceAsStream(name)) {
      return Asset.of("/" + name, Objects.requireNonNull(file).readAllBytes());
    }
  }

  private static Asset font(String name) throws IOException {
    return resource("fonts/" + name + ".woff2");
  }
}
