package dev.nthings.tessera.cli.worker;

import static java.nio.charset.StandardCharsets.UTF_8;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.asset.OutputPath;
import dev.nthings.tessera.cli.reply.Packaged;
import dev.nthings.tessera.cli.reply.Reply;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.site.CompiledSite;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/// Only the manifest uses JSON. The worker appends the documents and assets in manifest order as
/// length-prefixed bytes. Site URLs never become local filenames.
public final class PreviewSnapshot {
  private PreviewSnapshot() {}

  private record Manifest(
      Map<String, List<String>> stylesheets,
      List<Resource> assets,
      Map<String, Map<String, String>> headers,
      Map<String, String> siteHeaders,
      Map<String, String> redirects,
      List<Diagnostic> warnings) {}

  private record Resource(String path, String type) {}

  static Reply write(Path destination, CompiledSite site) {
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
            site.warnings());
    try (var out =
        new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(destination)))) {
      write(out, Packaged.JSON.toJson(manifest).getBytes(UTF_8));
      for (var html : site.pages().values()) {
        write(out, html.getBytes(UTF_8));
      }
      for (var asset : site.assets().values()) {
        write(out, asset.content());
      }
      return Reply.text("Snapshot compiled");
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  private static void write(DataOutputStream out, byte[] bytes) throws IOException {
    out.writeInt(bytes.length);
    out.write(bytes);
  }

  public static CompiledSite read(Path source) throws IOException {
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
      return new CompiledSite(
          pages,
          new LinkedHashMap<>(manifest.stylesheets()),
          assets,
          manifest.headers(),
          new LinkedHashMap<>(manifest.siteHeaders()),
          manifest.redirects(),
          manifest.warnings());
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
