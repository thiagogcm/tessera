package dev.nthings.tessera.site;

import com.google.errorprone.annotations.CheckReturnValue;
import dev.nthings.tessera.asset.OutputPath;
import dev.nthings.tessera.document.PageAddress;
import dev.nthings.tessera.page.PageDocument;
import java.net.URI;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/// A route and the [PageDocument] published there. The path is normalized as [PageAddress]
/// describes, so `guide/` and `/guide` name the same route. A blank or invalid path throws
/// IllegalArgumentException.
///
/// Navigation and search independently default to the document title.
public final class SiteRoute {
  /// The route that [#notFound] publishes.
  public static final String NOT_FOUND_PATH = "/404.html";

  private final PageAddress address;
  private final OutputPath path;
  private final PageDocument document;
  private final NavigationMetadata navigation;
  private final SearchMetadata search;

  private SiteRoute(
      PageAddress address,
      PageDocument document,
      NavigationMetadata navigation,
      SearchMetadata search) {
    this.address = address;
    this.path = OutputPath.of(address.routePath());
    if (path.isDirectory() && !path.value().equals("/")) {
      throw new IllegalArgumentException("Route path has an empty segment: " + path);
    }
    this.document = Objects.requireNonNull(document);
    this.navigation = Objects.requireNonNull(navigation);
    this.search = Objects.requireNonNull(search);
  }

  /// Creates a route publishing `document` at `path`.
  public static SiteRoute of(String path, PageDocument document) {
    return new SiteRoute(
        PageAddress.of(path),
        document,
        NavigationMetadata.of(document.title()),
        SearchMetadata.of(document.title()));
  }

  /// Creates the route at `/404.html`, the file Cloudflare Pages, Netlify and most static hosts
  /// serve, with status 404, for a URL that matches nothing. It is hidden from navigation and
  /// search, and has no canonical URL unless its document sets one, so it stays out of
  /// `sitemap.xml`. The host serves it at any depth, so its links must be root-relative (`/`) or
  /// absolute; a relative link reports `not-found-relative-link`.
  public static SiteRoute notFound(PageDocument document) {
    return of(NOT_FOUND_PATH, document)
        .withNavigation(NavigationMetadata.of(document.title()).withHidden())
        .withSearch(SearchMetadata.of(document.title()).withExcluded());
  }

  /// Replaces the navigation settings without changing search or page metadata.
  @CheckReturnValue
  public SiteRoute withNavigation(NavigationMetadata navigation) {
    return new SiteRoute(address, document, navigation, search);
  }

  /// Replaces search settings for the page and its sections.
  @CheckReturnValue
  public SiteRoute withSearch(SearchMetadata search) {
    return new SiteRoute(address, document, navigation, search);
  }

  /// Search uses the page description unless explicitly overridden.
  public @Nullable String searchDescription() {
    var text = search.description();
    return text == null ? document.description() : text;
  }

  /// The browser URL of the published page. Directory routes end in `/`; routes ending in `.html`
  /// keep their path.
  public URI documentUri() {
    return address.documentUri();
  }

  /// Where the page is published, without a base URL.
  public PageAddress address() {
    return address;
  }

  public OutputPath path() {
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
}
