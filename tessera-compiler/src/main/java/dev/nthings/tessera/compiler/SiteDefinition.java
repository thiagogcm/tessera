package dev.nthings.tessera.compiler;

import com.google.errorprone.annotations.CheckReturnValue;
import dev.nthings.tessera.document.PageAddress;
import java.net.URI;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.SequencedMap;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/// Multi-page static site specification. Create one with [#of(SiteRoute...)] and adjust it with the
/// `with` methods. Throws IllegalArgumentException if it has no routes.
///
/// Compilation settings ([dev.nthings.tessera.css.Theme] and [OutputMode]) live on [Compiler].
/// Defaults to [LinkSpeculation#PRERENDER].
///
/// - `routes`: the pages in declaration order, which sets the order of diagnostics, `sitemap.xml`
///   entries and `search-index.json` entries. Two routes with one path are reported as
///   `duplicate-route` when the site is compiled.
/// - `baseUrl`: the site origin without a trailing `/`, or `null`; it enables `sitemap.xml` and the
///   default canonical URL of each page
/// - `assets`: files published beside the pages. A file that shares its path with a route or
///   another file is reported as `file-path-collision` when the site is compiled.
/// - `fonts`: the self-hosted font faces, whose files are published beside the assets
/// - `notFoundPage`: the page published as `/404.html`, which static hosts serve for unknown URLs,
///   or `null` for none
/// - `headers`: the response headers every page and file gets, written to `/_headers` and applied
///   by [SitePreviewServer]
public final class SiteDefinition {
  private final List<SiteRoute> routes;
  private final @Nullable URI baseUrl;
  private final LinkSpeculation linkSpeculation;
  private final List<Asset> assets;
  private final List<FontFace> fonts;
  private final @Nullable PageDocument notFoundPage;
  private final SequencedMap<String, String> headers;
  private final Set<OutputPath> dynamicRoutes;
  private final Map<OutputPath, OutputPath> redirects;

  /// The headers a site sends by default: `X-Content-Type-Options: nosniff` and `Referrer-Policy:
  /// strict-origin-when-cross-origin`.
  public static final SequencedMap<String, String> DEFAULT_HEADERS = defaultHeaders();

  private static final Pattern HOST_PATH = Pattern.compile("[a-zA-Z0-9_~./-]*");

  private static final Pattern HEADER_NAME = Pattern.compile("[!#$%&'*+.^_`|~0-9A-Za-z-]+");

  /// The settings of a site under construction, so each `with` method changes one of them.
  private static final class Builder {
    private List<SiteRoute> routes;
    private @Nullable URI baseUrl;
    private LinkSpeculation linkSpeculation = LinkSpeculation.PRERENDER;
    private List<Asset> assets = List.of();
    private List<FontFace> fonts = List.of();
    private @Nullable PageDocument notFoundPage;
    private SequencedMap<String, String> headers = DEFAULT_HEADERS;
    private Set<OutputPath> dynamicRoutes = Set.of();
    private Map<OutputPath, OutputPath> redirects = Map.of();

    private Builder(List<SiteRoute> routes) {
      this.routes = routes;
    }

    private Builder(SiteDefinition site) {
      this.routes = site.routes;
      this.baseUrl = site.baseUrl;
      this.linkSpeculation = site.linkSpeculation;
      this.assets = site.assets;
      this.fonts = site.fonts;
      this.notFoundPage = site.notFoundPage;
      this.headers = site.headers;
      this.dynamicRoutes = site.dynamicRoutes;
      this.redirects = site.redirects;
    }
  }

  /// Throws IllegalArgumentException if there are no routes, a header name is not an HTTP token or
  /// a value holds a line break, a path is both a dynamic route and a redirect, or a redirect ends
  /// at another redirect.
  private SiteDefinition(Builder settings) {
    if (settings.routes.isEmpty()) {
      throw new IllegalArgumentException("SiteDefinition must contain at least one route");
    }
    var checked = new LinkedHashMap<String, String>();
    settings.headers.forEach((name, value) -> {
      if (!HEADER_NAME.matcher(name).matches()) {
        throw new IllegalArgumentException("Invalid response header name: " + name);
      }
      if (value.contains("\n") || value.contains("\r")) {
        throw new IllegalArgumentException("Response header " + name + " holds a line break");
      }
      checked.put(name, value.strip());
    });
    settings.redirects.forEach((from, to) -> {
      if (settings.dynamicRoutes.contains(from)) {
        throw new IllegalArgumentException("Path is both a dynamic route and a redirect: " + from);
      }
      if (settings.redirects.containsKey(to)) {
        throw new IllegalArgumentException(
            "Redirect " + from + " -> " + to + " ends at another redirect; target its destination");
      }
    });
    this.routes = List.copyOf(settings.routes);
    this.baseUrl = settings.baseUrl == null ? null : normalizeBaseUrl(settings.baseUrl);
    this.linkSpeculation = Objects.requireNonNull(settings.linkSpeculation);
    this.assets = List.copyOf(settings.assets);
    this.fonts = List.copyOf(settings.fonts);
    this.notFoundPage = settings.notFoundPage;
    this.headers = Collections.unmodifiableSequencedMap(checked);
    this.dynamicRoutes = Collections.unmodifiableSet(new LinkedHashSet<>(settings.dynamicRoutes));
    this.redirects = Collections.unmodifiableMap(new LinkedHashMap<>(settings.redirects));
  }

  /// A copy with `change` applied to its settings.
  private SiteDefinition with(Consumer<Builder> change) {
    var settings = new Builder(this);
    change.accept(settings);
    return new SiteDefinition(settings);
  }

  private static SequencedMap<String, String> defaultHeaders() {
    var headers = new LinkedHashMap<String, String>();
    headers.put("X-Content-Type-Options", "nosniff");
    headers.put("Referrer-Policy", "strict-origin-when-cross-origin");
    return Collections.unmodifiableSequencedMap(headers);
  }

  /// `uri` without its trailing `/`, validated as [PageAddress#withBaseUrl(URI)] validates it.
  private static URI normalizeBaseUrl(URI uri) {
    var root = PageAddress.of("/").withBaseUrl(uri).absoluteUrl().orElseThrow().toASCIIString();
    return URI.create(root.substring(0, root.length() - 1));
  }

  /// The route published at `path`, normalized like a route path (so `guide/` finds `/guide`), or
  /// empty when no route has that path. Throws IllegalArgumentException if `path` is blank.
  public Optional<SiteRoute> route(String path) {
    var normalized = OutputPath.normalizeRoute(path);
    return routes.stream().filter(route -> route.path().value().equals(normalized)).findFirst();
  }

  /// Returns a site with `routes` and default settings: no base URL, [LinkSpeculation#PRERENDER],
  /// no assets, no fonts, no 404 page and the [#DEFAULT_HEADERS].
  public static SiteDefinition of(SiteRoute... routes) {
    return of(List.of(routes));
  }

  /// Returns a site with `routes`, in iteration order, and default settings.
  public static SiteDefinition of(Collection<SiteRoute> routes) {
    return new SiteDefinition(new Builder(List.copyOf(routes)));
  }

  /// Returns a copy with `baseUrl`, which is prepended to each page's published URL in
  /// `sitemap.xml` and in each page's `<link rel="canonical">`, such as
  /// `URI.create("https://example.com")`. A trailing `/` is removed. Throws
  /// IllegalArgumentException unless the value is an absolute `http` or `https` URI with a host and
  /// no user info, path, query, or fragment.
  @CheckReturnValue
  public SiteDefinition withBaseUrl(URI baseUrl) {
    return with(settings -> settings.baseUrl = baseUrl);
  }

  /// Returns a copy with the same-site speculation rules added to each page's `<head>`.
  @CheckReturnValue
  public SiteDefinition withLinkSpeculation(LinkSpeculation linkSpeculation) {
    return with(settings -> settings.linkSpeculation = linkSpeculation);
  }

  /// Returns a copy that publishes `assets` beside the pages, replacing any earlier assets.
  @CheckReturnValue
  public SiteDefinition withAssets(List<Asset> assets) {
    return with(settings -> settings.assets = assets);
  }

  /// Returns a copy with the self-hosted `fonts`, replacing any earlier fonts. Each file is
  /// published like an asset, every page's stylesheet declares each face, and a preloaded face
  /// ([FontFace#withPreload()]) is preloaded by every page.
  @CheckReturnValue
  public SiteDefinition withFonts(List<FontFace> fonts) {
    return with(settings -> settings.fonts = fonts);
  }

  /// Returns a copy that publishes `page` as `/404.html`, the file Cloudflare Pages, Netlify and
  /// most static hosts serve, with status 404, for a URL that matches nothing. Build it with the
  /// site's own layout. The host serves it at any depth, so its links must be root-relative (`/`)
  /// or absolute; a relative link reports `not-found-relative-link`. It stays out of `sitemap.xml`
  /// and `search-index.json`.
  @CheckReturnValue
  public SiteDefinition withNotFoundPage(PageDocument page) {
    return with(settings -> settings.notFoundPage = page);
  }

  /// Returns a copy that sends `headers` with every page and file, replacing the earlier ones (by
  /// default [#DEFAULT_HEADERS]), such as a `Content-Security-Policy` or `Permissions-Policy`. Pass
  /// an empty map to send none.
  @CheckReturnValue
  public SiteDefinition withHeaders(SequencedMap<String, String> headers) {
    return with(settings -> settings.headers = headers);
  }

  /// Replaces the exact paths served by the host application. No files are generated for them.
  /// Throws IllegalArgumentException if a path is also a redirect source.
  @CheckReturnValue
  public SiteDefinition withDynamicRoutes(String... paths) {
    var endpoints = new LinkedHashSet<OutputPath>();
    for (var path : paths) {
      endpoints.add(hostPath(path));
    }
    return with(settings -> settings.dynamicRoutes = endpoints);
  }

  /// Adds a permanent redirect between exact, root-relative paths. The destination must be a
  /// published page, file or dynamic endpoint, reported as `invalid-redirect` when the site is
  /// compiled. Throws IllegalArgumentException if `from` is already redirected or is a dynamic
  /// route, or if the redirect would chain with another one.
  @CheckReturnValue
  public SiteDefinition withRedirect(String from, String to) {
    var redirects = new LinkedHashMap<>(this.redirects);
    if (redirects.putIfAbsent(hostPath(from), hostPath(to)) != null) {
      throw new IllegalArgumentException("Duplicate redirect: " + from);
    }
    return with(settings -> settings.redirects = redirects);
  }

  /// `path` as an [OutputPath] that host rule files can hold verbatim: unreserved URL characters
  /// only.
  private static OutputPath hostPath(String path) {
    if (!HOST_PATH.matcher(path).matches()) {
      throw new IllegalArgumentException("Host paths use only letters, digits and _~.-/: " + path);
    }
    return OutputPath.of(path);
  }

  public List<SiteRoute> routes() {
    return routes;
  }

  public @Nullable URI baseUrl() {
    return baseUrl;
  }

  public LinkSpeculation linkSpeculation() {
    return linkSpeculation;
  }

  public List<Asset> assets() {
    return assets;
  }

  public List<FontFace> fonts() {
    return fonts;
  }

  public @Nullable PageDocument notFoundPage() {
    return notFoundPage;
  }

  public SequencedMap<String, String> headers() {
    return headers;
  }

  public Set<OutputPath> dynamicRoutes() {
    return dynamicRoutes;
  }

  public Map<OutputPath, OutputPath> redirects() {
    return redirects;
  }

  @Override
  public boolean equals(@Nullable Object other) {
    return this == other
        || (other instanceof SiteDefinition that
            && Objects.equals(routes, that.routes)
            && Objects.equals(baseUrl, that.baseUrl)
            && Objects.equals(linkSpeculation, that.linkSpeculation)
            && Objects.equals(assets, that.assets)
            && Objects.equals(fonts, that.fonts)
            && Objects.equals(notFoundPage, that.notFoundPage)
            && Objects.equals(headers, that.headers)
            && Objects.equals(dynamicRoutes, that.dynamicRoutes)
            && Objects.equals(redirects, that.redirects));
  }

  @Override
  public int hashCode() {
    return Objects.hash(
        routes,
        baseUrl,
        linkSpeculation,
        assets,
        fonts,
        notFoundPage,
        headers,
        dynamicRoutes,
        redirects);
  }
}
