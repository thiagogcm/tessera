package dev.nthings.tessera.site;

import com.google.errorprone.annotations.CheckReturnValue;
import dev.nthings.tessera.asset.OutputPath;
import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.document.PageAddress;
import dev.nthings.tessera.page.PageDocument;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/// One page of a site: its path, its [PageDocument], and how navigation and search show it. The
/// path is normalized as [PageAddress] describes, so `guide/` and `/guide` name the same route. A
/// blank or invalid path throws IllegalArgumentException.
///
/// The title of the page is also its label in navigation and search:
///
/// ```java
/// SiteRoute.of("/guide", "Installation guide", body)
///     .withDescription("Set up Tessera")
///     .withLabel("Install")
///     .withGroup("Guides");
/// ```
///
/// [SiteDefinition#withLayout(PageLayout)] and [SiteDefinition#withTitleSuffix(String)] add what
/// every page shares.
public final class SiteRoute {
  /// The route that [#notFound] publishes.
  public static final String NOT_FOUND_PATH = "/404.html";

  private final PageAddress address;
  private final PageDocument document;
  private final NavigationMetadata navigation;
  private final SearchMetadata search;
  private final boolean exactTitle;

  private SiteRoute(
      PageAddress address,
      PageDocument document,
      NavigationMetadata navigation,
      SearchMetadata search,
      boolean exactTitle) {
    var path = OutputPath.of(address.routePath());
    if (path.isDirectory() && !path.value().equals("/")) {
      throw new IllegalArgumentException("Route path has an empty segment: " + path);
    }
    this.address = address;
    this.document = Objects.requireNonNull(document);
    this.navigation = Objects.requireNonNull(navigation);
    this.search = Objects.requireNonNull(search);
    this.exactTitle = exactTitle;
  }

  /// Creates an English page at `path` whose body is `body`. `title` also labels it in navigation
  /// and search.
  public static SiteRoute of(String path, String title, Content body) {
    return of(path, PageDocument.of(title, body));
  }

  /// Creates a route publishing `document` at `path`. Use it for a page in another language or with
  /// [search engine settings][PageDocument#withSeo].
  public static SiteRoute of(String path, PageDocument document) {
    return new SiteRoute(
        PageAddress.of(path),
        document,
        NavigationMetadata.of(document.title()),
        SearchMetadata.of(document.title()),
        false);
  }

  /// Creates the English page at `/404.html` that [#notFound(PageDocument)] describes.
  public static SiteRoute notFound(String title, Content body) {
    return notFound(PageDocument.of(title, body));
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

  /// Returns a copy with `description`, as [PageDocument#withDescription(String)] does.
  @CheckReturnValue
  public SiteRoute withDescription(String description) {
    return withDocument(document.withDescription(description));
  }

  /// Returns a copy whose `<title>` is exactly `title`, without the [title
  /// suffix][SiteDefinition#withTitleSuffix(String)] of the site. Its labels in navigation and
  /// search stay.
  @CheckReturnValue
  public SiteRoute withDocumentTitle(String title) {
    return new SiteRoute(address, document.withTitle(title), navigation, search, true);
  }

  /// Returns a copy that navigation links to as `label`, usually shorter than the title.
  @CheckReturnValue
  public SiteRoute withLabel(String label) {
    return withNavigation(navigation.withLabel(label));
  }

  /// Returns a copy filed under `group`: the pager stays within the group, and search uses it as
  /// the category. Throws IllegalArgumentException if `group` is blank.
  @CheckReturnValue
  public SiteRoute withGroup(String group) {
    return withNavigation(navigation.withGroup(group)).withSearch(search.withCategory(group));
  }

  /// Replaces the navigation settings without changing search or page metadata.
  @CheckReturnValue
  public SiteRoute withNavigation(NavigationMetadata navigation) {
    return new SiteRoute(address, document, navigation, search, exactTitle);
  }

  /// Replaces search settings for the page and its sections.
  @CheckReturnValue
  public SiteRoute withSearch(SearchMetadata search) {
    return new SiteRoute(address, document, navigation, search, exactTitle);
  }

  private SiteRoute withDocument(PageDocument document) {
    return new SiteRoute(address, document, navigation, search, exactTitle);
  }

  /// This page as its site publishes it. The layout runs when the page is compiled.
  SiteRoute finished(@Nullable PageLayout layout, String titleSuffix, List<SiteRoute> pages) {
    var titled = exactTitle ? document : document.withTitle(document.title() + titleSuffix);
    if (layout == null) {
      return withDocument(titled);
    }
    Content body = () -> layout.wrap(this, pages).intoElement();
    return withDocument(titled.withBody(body));
  }

  /// The path to link to, such as `/guide/`. A page whose path ends in `.html` keeps it. The
  /// compiler adds the path of the base URL to the link.
  public String path() {
    return address.documentUri().toASCIIString();
  }

  /// Where the page is published, without a base URL.
  public PageAddress address() {
    return address;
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

  /// Search uses the page description unless explicitly overridden.
  public @Nullable String searchDescription() {
    var text = search.description();
    return text == null ? document.description() : text;
  }
}
