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
import dev.nthings.tessera.compiler.Asset;
import dev.nthings.tessera.compiler.CompiledSite;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.compiler.FontFace;
import dev.nthings.tessera.compiler.GraalWebImage;
import dev.nthings.tessera.compiler.SiteDefinition;
import dev.nthings.tessera.compiler.SitePreviewServer;
import dev.nthings.tessera.compiler.SiteWriter;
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
public final class Site {
  private Site() {}

  /// Options: `--output <dir>`, `--local <dir>` to read the projects from clones next to each other
  /// instead of GitHub, `--lab <dir>` for the browser images, and `--serve <port>`.
  public static void main(String[] args) throws IOException, InterruptedException {
    var output = Path.of(option(args, "--output", "target/site"));
    var local = option(args, "--local", null);
    var images = Path.of(option(args, "--lab", "../lab/target"));
    // The images are large, so they are compressed while the projects are read.
    var labs =
        CompletableFuture.supplyAsync(
            () -> new Trial.Labs(lab(images, "adf"), lab(images, "otlp"), lab(images, "lucene")));
    var library =
        Library.read(
            Path.of("content"), Path.of("target/sources"), local == null ? null : Path.of(local));
    var site = compile(library, labs.join());
    SiteWriter.writeToDirectory(site, output);
    System.out.println("Wrote " + site.pages().size() + " pages to " + output.toAbsolutePath());
    var port = option(args, "--serve", null);
    if (port != null) {
      try (var server = SitePreviewServer.start(site, Integer.parseInt(port))) {
        System.out.println("Serving " + server.baseUrl());
        Thread.currentThread().join();
      }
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

  /// Compiles the site twice: the search and the related sections need the text of all pages.
  static CompiledSite compile(Library library, Trial.Labs labs) throws IOException {
    var entries = Entries.of(library, compile(library, labs, null));
    var related = new HashMap<String, List<Related>>();
    for (var project : library.projects()) {
      related.putAll(Related.of(Entries.docs(entries, project)));
    }
    return compile(library, labs, new Pages.Findings(SearchIndex.write(entries), related));
  }

  private static CompiledSite compile(
      Library library, Trial.Labs labs, Pages.@Nullable Findings findings) throws IOException {
    var shell = new Shell(Pages.revision(library.revision(), null));
    var assets = new ArrayList<>(library.assets());
    if (findings != null) {
      assets.add(Asset.text(SearchBench.INDEX, findings.index()));
    }
    var site =
        SiteDefinition.of(new Pages(library, shell, labs, findings).routes())
            .withBaseUrl(URI.create("https://nthings.dev"))
            .withAssets(assets)
            .withFonts(fonts())
            .withIcon(icon())
            .withDynamicRoutes("/api/confluence-adf.json");
    return Compiler.forSite()
        .withTheme(Look.theme())
        .withDocumentStyles(document -> {
          Look.document(document);
          Symbols.document(document);
          Reading.document(document);
        })
        .compile(site);
  }

  private static List<FontFace> fonts() throws IOException {
    return List.of(
        FontFace.of(Look.SANS, font("archivo"))
            .withWeight(100, 900)
            .withStretch(62, 125)
            .withPreload(),
        FontFace.of(Look.SANS, font("archivo-italic")).withWeight(100, 900).withItalic(),
        FontFace.of(Look.MONO, font("martian-mono")).withWeight(100, 800).withStretch(75, 112));
  }

  private static Asset icon() throws IOException {
    try (var file = Site.class.getResourceAsStream("favicon.svg")) {
      return Asset.of("/favicon.svg", Objects.requireNonNull(file).readAllBytes());
    }
  }

  private static Asset font(String name) throws IOException {
    try (var file = Site.class.getResourceAsStream("fonts/" + name + ".woff2")) {
      return Asset.of("/fonts/" + name + ".woff2", Objects.requireNonNull(file).readAllBytes());
    }
  }

  private static @Nullable String option(String[] args, String name, @Nullable String fallback) {
    var at = List.of(args).indexOf(name);
    return at < 0 ? fallback : args[at + 1];
  }
}
