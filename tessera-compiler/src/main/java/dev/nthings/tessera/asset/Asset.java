package dev.nthings.tessera.asset;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Base64;
import java.util.Locale;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/// A file published at `path`: a static file registered on a site, or a stylesheet, script or
/// bundle resource produced under `OutputMode.external`.
///
/// The path is an [OutputPath] that does not end in `/`; the content type must not be blank.
/// Violations throw IllegalArgumentException. Site compilation checks local `href`, `src` and
/// `poster` URLs, candidates in `srcset` and `imagesrcset`, and root-relative `CssImage.url` images
/// against routes and registered assets. The record holds its own copy of the bytes.
public record Asset(OutputPath path, String contentType, byte[] content) {
  private static final String BINARY = "application/octet-stream";

  public Asset {
    if (path.isDirectory()) {
      throw new IllegalArgumentException("Asset path must name a file: " + path);
    }
    if (contentType.isBlank()) {
      throw new IllegalArgumentException("Asset content type cannot be blank: " + path);
    }
    content = content.clone();
  }

  /// Creates an asset with `content`, inferring the content type from the extension of `path`
  /// (`application/octet-stream` when unknown).
  public static Asset of(String path, byte[] content) {
    return new Asset(OutputPath.of(path), contentTypeFor(path), content);
  }

  /// Creates a UTF-8 text asset, such as SVG, JSON or CSS, with the content type inferred from the
  /// extension of `path` (`text/plain` when unknown).
  public static Asset text(String path, String content) {
    var type = contentTypeFor(path);
    return new Asset(
        OutputPath.of(path),
        type.equals(BINARY) ? "text/plain; charset=utf-8" : type,
        content.getBytes(StandardCharsets.UTF_8));
  }

  /// Reads `source` into memory now and creates an asset at `path` from its bytes. Throws
  /// UncheckedIOException if the file cannot be read.
  public static Asset file(String path, Path source) {
    try {
      return of(path, Files.readAllBytes(source));
    } catch (IOException e) {
      throw new UncheckedIOException("Cannot read asset " + source, e);
    }
  }

  /// The encoded, root-relative URL to use in HTML and CSS. For example the file path "/photos/100%
  /// sun.jpg" becomes "/photos/100%25%20sun.jpg".
  public String url() {
    try {
      return new URI(null, null, path.value(), null).toASCIIString();
    } catch (URISyntaxException failure) {
      throw new IllegalArgumentException("Invalid asset path: " + path, failure);
    }
  }

  /// The file itself as a `data:` URL, for a page that travels as a single document. It takes about
  /// a third more bytes than the file. Pass it wherever [#url()] goes, such as `CssImage.url`, and
  /// store an image that several styles use in a `DesignToken.Image` to hold it once.
  public String dataUrl() {
    return "data:"
        + contentType.replace(" ", "")
        + ";base64,"
        + Base64.getEncoder().encodeToString(content);
  }

  /// The length of the file in bytes, without copying its content.
  public int byteLength() {
    return content.length;
  }

  /// A copy of the file's bytes.
  @Override
  public byte[] content() {
    return content.clone();
  }

  /// The content decoded as UTF-8, for text assets such as stylesheets and modules.
  public String textContent() {
    return new String(content, StandardCharsets.UTF_8);
  }

  @Override
  public boolean equals(@Nullable Object other) {
    return other instanceof Asset asset
        && path.equals(asset.path)
        && contentType.equals(asset.contentType)
        && Arrays.equals(content, asset.content);
  }

  @Override
  public int hashCode() {
    return 31 * Objects.hash(path, contentType) + Arrays.hashCode(content);
  }

  @Override
  public String toString() {
    return "Asset[path="
        + path
        + ", contentType="
        + contentType
        + ", bytes="
        + content.length
        + "]";
  }

  private static String contentTypeFor(String path) {
    var name = path.toLowerCase(Locale.ROOT);
    var dot = name.lastIndexOf('.');
    var ext = dot >= 0 ? name.substring(dot + 1) : "";
    return switch (ext) {
      case "svg" -> "image/svg+xml";
      case "png" -> "image/png";
      case "jpg", "jpeg" -> "image/jpeg";
      case "webp" -> "image/webp";
      case "avif" -> "image/avif";
      case "gif" -> "image/gif";
      case "ico" -> "image/x-icon";
      case "woff2" -> "font/woff2";
      case "woff" -> "font/woff";
      case "ttf" -> "font/ttf";
      case "otf" -> "font/otf";
      case "css" -> "text/css; charset=utf-8";
      case "js", "mjs" -> "text/javascript; charset=utf-8";
      case "json", "webmanifest", "map" -> "application/json; charset=utf-8";
      case "txt" -> "text/plain; charset=utf-8";
      case "xml" -> "application/xml; charset=utf-8";
      case "pdf" -> "application/pdf";
      case "wasm" -> "application/wasm";
      case "html", "htm" -> "text/html; charset=utf-8";
      case "csv" -> "text/csv; charset=utf-8";
      case "vtt" -> "text/vtt; charset=utf-8";
      case "mp4" -> "video/mp4";
      case "webm" -> "video/webm";
      case "mp3" -> "audio/mpeg";
      default -> BINARY;
    };
  }
}
