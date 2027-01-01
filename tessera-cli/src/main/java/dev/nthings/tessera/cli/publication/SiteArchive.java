package dev.nthings.tessera.cli.publication;

import static java.nio.charset.StandardCharsets.UTF_8;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.asset.OutputPath;
import dev.nthings.tessera.cli.protocol.Packaged;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.diagnostic.StyleReport;
import dev.nthings.tessera.page.EmbeddedResource;
import dev.nthings.tessera.page.PublishedBundle;
import dev.nthings.tessera.page.PublishedWorker;
import dev.nthings.tessera.site.CompiledSite;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import org.jspecify.annotations.Nullable;

/// A compiled site in one file. The manifest fixes page and asset order. Each body and optional
/// per-route declaration report is length-prefixed. Reading one route skips the other reports. URLs
/// never become filenames.
public final class SiteArchive {
  private SiteArchive() {}

  static final int VERSION = 2;

  private record Page(
      String route,
      List<String> stylesheets,
      Map<String, String> headers,
      List<PublishedBundle> bundles,
      List<PublishedWorker> workers,
      List<EmbeddedResource> embedded,
      List<Diagnostic> warnings) {
    Page(String route, CompiledSite.Route page) {
      this(
          route,
          page.stylesheets(),
          page.headers(),
          page.bundles(),
          page.workers(),
          page.embedded(),
          page.warnings());
    }

    CompiledSite.Route withBody(String html) {
      return new CompiledSite.Route(
          html, stylesheets, headers, bundles, workers, embedded, warnings);
    }
  }

  private record Manifest(
      String basePath,
      List<Page> pages,
      List<Resource> assets,
      Map<String, String> siteHeaders,
      Map<String, String> redirects,
      List<Diagnostic> siteWarnings,
      Publications.@Nullable Build publication,
      Map<String, String> paths) {}

  record Contents(
      CompiledSite site,
      Publications.@Nullable Build publication,
      Map<String, String> paths,
      @Nullable StyleReport styles) {}

  private record Resource(String path, String type) {}

  public static void write(Path destination, CompiledSite site) {
    try (var out = Files.newOutputStream(destination)) {
      write(out, site, null, Map.of(), Map.of());
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  static void write(
      OutputStream destination,
      CompiledSite site,
      Publications.@Nullable Build publication,
      Map<String, String> paths,
      Map<String, StyleReport> reports)
      throws IOException {
    var resources =
        site.assets().entrySet().stream()
            .map(e -> new Resource(e.getKey(), e.getValue().contentType()))
            .toList();
    var manifest =
        new Manifest(
            site.basePath(),
            site.pages().entrySet().stream()
                .map(entry -> new Page(entry.getKey(), entry.getValue()))
                .toList(),
            resources,
            site.siteHeaders(),
            site.redirects(),
            site.siteWarnings(),
            publication,
            paths);
    try (var out = new DataOutputStream(new BufferedOutputStream(destination))) {
      out.writeInt(VERSION);
      write(out, Packaged.JSON.toJson(manifest).getBytes(UTF_8));
      for (var page : manifest.pages()) {
        write(out, site.page(page.route()).html().getBytes(UTF_8));
      }
      for (var asset : site.assets().values()) {
        write(out, asset.content());
      }
      if (publication != null && publication.sources()) {
        for (var route : site.pages().keySet()) {
          var buffer = new ByteArrayOutputStream();
          try (var writer = new OutputStreamWriter(new GZIPOutputStream(buffer), UTF_8)) {
            Packaged.JSON.toJson(java.util.Objects.requireNonNull(reports.get(route)), writer);
          }
          out.writeInt(buffer.size());
          buffer.writeTo(out);
        }
      }
    }
  }

  private static void write(DataOutputStream out, byte[] bytes) throws IOException {
    out.writeInt(bytes.length);
    out.write(bytes);
  }

  public static CompiledSite read(Path source) throws IOException {
    try (var in = new BufferedInputStream(Files.newInputStream(source))) {
      return read(in, "").site();
    }
  }

  /// Reads a site with the declaration report of one route, or no report when it is empty.
  static Contents read(InputStream source, String selected) throws IOException {
    try (var in = new DataInputStream(source)) {
      if (in.readInt() != VERSION) {
        throw new IOException("Incompatible site archive. Prepare this target again.");
      }
      var manifest = Packaged.JSON.fromJson(new String(read(in), UTF_8), Manifest.class);
      var pages = new LinkedHashMap<String, CompiledSite.Route>();
      for (var page : manifest.pages()) {
        pages.put(page.route(), page.withBody(new String(read(in), UTF_8)));
      }
      var assets = new LinkedHashMap<String, Asset>();
      for (var resource : manifest.assets()) {
        var asset = new Asset(OutputPath.of(resource.path()), resource.type(), read(in));
        assets.put(resource.path(), asset);
      }
      var site =
          new CompiledSite(
              manifest.basePath(),
              pages,
              assets,
              new LinkedHashMap<>(manifest.siteHeaders()),
              manifest.redirects(),
              manifest.siteWarnings());
      StyleReport styles = null;
      var publication = manifest.publication();
      if (publication != null && publication.sources() && !selected.isEmpty()) {
        for (var route : pages.keySet()) {
          if (route.equals(selected)) {
            try (var reader =
                new InputStreamReader(
                    new GZIPInputStream(new ByteArrayInputStream(read(in))), UTF_8)) {
              styles = Packaged.JSON.fromJson(reader, StyleReport.class);
            }
            break;
          }
          in.skipNBytes(in.readInt());
        }
      }
      return new Contents(site, publication, manifest.paths(), styles);
    }
  }

  private static byte[] read(DataInputStream in) throws IOException {
    int length = in.readInt();
    var bytes = in.readNBytes(length);
    if (bytes.length != length) {
      throw new EOFException("Incomplete site archive");
    }
    return bytes;
  }
}
