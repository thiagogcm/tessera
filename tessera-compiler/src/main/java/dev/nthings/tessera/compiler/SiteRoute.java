package dev.nthings.tessera.compiler;

import com.google.errorprone.annotations.CheckReturnValue;
import dev.nthings.tessera.document.PageAddress;
import java.net.URI;
import java.nio.file.Path;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/// A route and the [PageDocument] published there. The path is normalized: it is trimmed, gains a
/// leading `/`, and loses one trailing `/` except on the root, so `guide/` and `/guide` name the
/// same route. A blank path throws IllegalArgumentException.
///
/// Navigation and search independently default to the document title.
public final class SiteRoute {
  private final String path;
  private final PageDocument document;
  private final NavigationMetadata navigation;
  private final SearchMetadata search;

  private SiteRoute(
      String path, PageDocument document, NavigationMetadata navigation, SearchMetadata search) {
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
    this.navigation = Objects.requireNonNull(navigation);
    this.search = Objects.requireNonNull(search);
  }

  /// Creates a route publishing `document` at `path`.
  public static SiteRoute of(String path, PageDocument document) {
    return new SiteRoute(
        path,
        document,
        NavigationMetadata.of(document.title()),
        SearchMetadata.of(document.title()));
  }

  /// Replaces the navigation settings without changing search or page metadata.
  @CheckReturnValue
  public SiteRoute withNavigation(NavigationMetadata navigation) {
    return new SiteRoute(path, document, navigation, search);
  }

  /// Replaces search settings for the page and its sections.
  @CheckReturnValue
  public SiteRoute withSearch(SearchMetadata search) {
    return new SiteRoute(path, document, navigation, search);
  }

  /// Normalizes a route path: trims it, adds a leading `/`, and removes one trailing `/` except on
  /// the root. Throws IllegalArgumentException if `rawPath` is blank.
  public static String normalizePath(String rawPath) {
    return PageAddress.of(rawPath).routePath();
  }

  /// Search uses the page description unless explicitly overridden.
  public @Nullable String searchDescription() {
    var text = search.description();
    return text == null ? document.description() : text;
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

  public NavigationMetadata navigation() {
    return navigation;
  }

  public SearchMetadata search() {
    return search;
  }

  @Override
  public boolean equals(@Nullable Object other) {
    return this == other
        || (other instanceof SiteRoute that
            && Objects.equals(path, that.path)
            && Objects.equals(document, that.document)
            && navigation.equals(that.navigation)
            && search.equals(that.search));
  }

  @Override
  public int hashCode() {
    return Objects.hash(path, document, navigation, search);
  }
}
