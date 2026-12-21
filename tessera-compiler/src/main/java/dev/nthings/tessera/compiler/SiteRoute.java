package dev.nthings.tessera.compiler;

import com.google.errorprone.annotations.CheckReturnValue;
import dev.nthings.tessera.document.PageAddress;
import java.net.URI;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/// A route and the [PageDocument] published there. The path is normalized: it is trimmed, gains a
/// leading `/`, and loses one trailing `/` except on the root, so `guide/` and `/guide` name the
/// same route. A blank path throws IllegalArgumentException.
///
/// Create a route with [#of(String, PageDocument)] and optionally refine it with
/// [#withTitle(String)], which replaces the label in navigation and search without altering
/// `<title>`. Page metadata such as the description belongs to the [PageDocument].
public final class SiteRoute {
  private final String path;
  private final PageDocument document;
  private final @Nullable String title;
  private final List<String> keywords;

  private SiteRoute(
      String path, PageDocument document, @Nullable String title, List<String> keywords) {
    path = normalizePath(path);
    if (path.contains("//")
        || path.contains("\\")
        || (path + "/").contains("/./")
        || (path + "/").contains("/../")
        || path.indexOf('\0') >= 0) {
      throw new IllegalArgumentException("Invalid route output path: " + path);
    }
    this.path = path;
    this.document = Objects.requireNonNull(document);
    this.title = title;
    this.keywords = List.copyOf(keywords);
  }

  /// Creates a route publishing `document` at `path`.
  public static SiteRoute of(String path, PageDocument document) {
    return new SiteRoute(path, document, null, List.of());
  }

  /// Returns a copy of this route with `title` for navigation and search labels.
  @CheckReturnValue
  public SiteRoute withTitle(String title) {
    return new SiteRoute(path, document, title, keywords);
  }

  /// Replaces the terms used to find this page and its sections, such as tags or synonyms.
  @CheckReturnValue
  public SiteRoute withKeywords(List<String> keywords) {
    return new SiteRoute(path, document, title, keywords);
  }

  /// Normalizes a route path: trims it, adds a leading `/`, and removes one trailing `/` except on
  /// the root. Throws IllegalArgumentException if `rawPath` is blank.
  public static String normalizePath(String rawPath) {
    return PageAddress.of(rawPath).routePath();
  }

  /// The title shown in navigation and search: `title` if set, otherwise the document title.
  public String displayTitle() {
    return title != null ? title : document.title();
  }

  /// The browser URL of the published page. Directory routes end in `/`; routes ending in `.html`
  /// keep their path.
  public URI documentUri() {
    return documentUriFor(path);
  }

  static URI documentUriFor(String routePath) {
    return PageAddress.of(routePath).documentUri();
  }

  /// The output file of a normalized route, relative to the output directory, such as
  /// `guide/index.html`.
  static Path outputPathFor(String routePath) {
    if ("/".equals(routePath)) {
      return Path.of("index.html");
    }
    var stripped = routePath.substring(1);
    if (stripped.endsWith(".html")) {
      return Path.of(stripped);
    }
    return Path.of(stripped, "index.html");
  }

  /// The URL path of the output file of a normalized route, such as `/guide/index.html`.
  static String outputUrlPathFor(String routePath) {
    return "/" + outputPathFor(routePath).toString().replace('\\', '/');
  }

  public String path() {
    return path;
  }

  public PageDocument document() {
    return document;
  }

  public @Nullable String title() {
    return title;
  }

  public List<String> keywords() {
    return keywords;
  }

  @Override
  public boolean equals(@Nullable Object other) {
    return this == other
        || (other instanceof SiteRoute that
            && Objects.equals(path, that.path)
            && Objects.equals(document, that.document)
            && Objects.equals(title, that.title)
            && Objects.equals(keywords, that.keywords));
  }

  @Override
  public int hashCode() {
    return Objects.hash(path, document, title, keywords);
  }
}
