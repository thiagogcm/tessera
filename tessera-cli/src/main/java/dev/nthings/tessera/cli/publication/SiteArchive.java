package dev.nthings.tessera.cli.publication;

import static java.nio.charset.StandardCharsets.UTF_8;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.asset.OutputPath;
import dev.nthings.tessera.cli.protocol.Packaged;
import dev.nthings.tessera.cli.protocol.Reply;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.diagnostic.StyleReport;
import dev.nthings.tessera.page.PublicationSizes.Bundle;
import dev.nthings.tessera.site.CompiledSite;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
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

  private record Manifest(
      Map<String, List<String>> stylesheets,
      List<Resource> assets,
      Map<String, Map<String, String>> headers,
      Map<String, String> siteHeaders,
      Map<String, String> redirects,
      List<Bundle> bundles,
      List<Diagnostic> warnings,
      Publications.@Nullable Build publication,
      Map<String, String> paths) {}

  /// A saved site with its publication, its Java source paths and the report of one route.
  public record Contents(
      CompiledSite site,
      Publications.@Nullable Build publication,
      Map<String, String> paths,
      @Nullable StyleReport styles) {}

  private record Resource(String path, String type) {}

  public static Reply write(Path destination, CompiledSite site) {
    try (var out = Files.newOutputStream(destination)) {
      write(out, site, null, Map.of(), Map.of());
      return Reply.text("Snapshot compiled");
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
            site.stylesheets(),
            resources,
            site.headers(),
            site.siteHeaders(),
            site.redirects(),
            site.bundles(),
            site.warnings(),
            publication,
            paths);
    try (var out = new DataOutputStream(new BufferedOutputStream(destination))) {
      write(out, Packaged.JSON.toJson(manifest).getBytes(UTF_8));
      for (var html : site.pages().values()) {
        write(out, html.getBytes(UTF_8));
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
    return read(source, "").site();
  }

  static Contents read(Path source, String selected) throws IOException {
    try (var in = new DataInputStream(new BufferedInputStream(Files.newInputStream(source)))) {
      var manifest = Packaged.JSON.fromJson(new String(read(in), UTF_8), Manifest.class);
      var pages = new LinkedHashMap<String, String>();
      for (var route : manifest.stylesheets().keySet()) {
        pages.put(route, new String(read(in), UTF_8));
      }
      var assets = new LinkedHashMap<String, Asset>();
      for (var resource : manifest.assets()) {
        var asset = new Asset(OutputPath.of(resource.path()), resource.type(), read(in));
        assets.put(resource.path(), asset);
      }
      var site =
          new CompiledSite(
              pages,
              new LinkedHashMap<>(manifest.stylesheets()),
              assets,
              manifest.headers(),
              new LinkedHashMap<>(manifest.siteHeaders()),
              manifest.redirects(),
              manifest.bundles(),
              manifest.warnings());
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
      throw new EOFException("Incomplete preview snapshot");
    }
    return bytes;
  }
}
