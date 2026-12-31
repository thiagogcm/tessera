package dev.nthings.tessera.site;

import com.google.errorprone.annotations.CheckReturnValue;
import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.asset.OutputMode;
import dev.nthings.tessera.asset.OutputPath;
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
/// Compilation settings ([dev.nthings.tessera.css.Theme] and [OutputMode]) live on
/// [Compiler][dev.nthings.tessera.compiler.Compiler]. Defaults to [LinkSpeculation#PRERENDER].
///
/// - `routes`: the pages in declaration order, which sets the order of diagnostics, `sitemap.xml`
///   entries and `search-index.json` entries. Each has the layout and the title suffix of the site.
///   Two routes with one path are reported as `duplicate-route` when the site is compiled.
/// - `baseUrl`: the URL the site is published at without a trailing `/`, or `null`; it enables
///   `sitemap.xml` and the default canonical URL of each page, and its path starts every URL the
///   site emits
/// - `assets`: files published beside the pages. A file that shares its path with a route or
///   another file is reported as `file-path-collision` when the site is compiled.
/// - `fonts`: the self-hosted font faces, whose files are published beside the assets
/// - `icon`: the image browsers show for the site in tabs and bookmarks, or `null`
/// - `headers`: the response headers every page and file gets, written to `/_headers` and applied
///   by [SitePreviewServer][dev.nthings.tessera.publish.SitePreviewServer]
public final class SiteDefinition {
  private final Settings settings;

  /// The routes with the layout and the title suffix of the site.
  private final List<SiteRoute> pages;

  /// The headers a site sends by default: `X-Content-Type-Options: nosniff` and `Referrer-Policy:
  /// strict-origin-when-cross-origin`.
  public static final SequencedMap<String, String> DEFAULT_HEADERS = defaultHeaders();

  private static final Pattern HOST_PATH = Pattern.compile("[a-zA-Z0-9_~./-]*");

  private static final Pattern HEADER_NAME = Pattern.compile("[!#$%&'*+.^_`|~0-9A-Za-z-]+");

  /// The settings of one site, assigned only before the site that holds them exists.
  private static final class Settings {
    private final List<SiteRoute> routes;
    private @Nullable PageLayout layout;
    private String titleSuffix = "";
    private @Nullable URI baseUrl;
    private LinkSpeculation linkSpeculation = LinkSpeculation.PRERENDER;
    private List<Asset> assets = List.of();
    private List<FontFace> fonts = List.of();
    private @Nullable Asset icon;
    private SequencedMap<String, String> headers = DEFAULT_HEADERS;
    private Set<String> dynamicRoutes = Set.of();
    private Map<String, String> redirects = Map.of();

    private Settings(List<SiteRoute> routes) {
      this.routes = routes;
    }

    private Settings(Settings other) {
      this.routes = other.routes;
      this.layout = other.layout;
      this.titleSuffix = other.titleSuffix;
      this.baseUrl = other.baseUrl;
      this.linkSpeculation = other.linkSpeculation;
      this.assets = other.assets;
      this.fonts = other.fonts;
      this.icon = other.icon;
      this.headers = other.headers;
      this.dynamicRoutes = other.dynamicRoutes;
      this.redirects = other.redirects;
    }
  }

  /// Throws IllegalArgumentException if a path is both a dynamic route and a redirect, or a
  /// redirect ends at another redirect.
  private SiteDefinition(Settings settings) {
    settings.redirects.forEach((from, to) -> {
      if (settings.dynamicRoutes.contains(from)) {
        throw new IllegalArgumentException("Path is both a dynamic route and a redirect: " + from);
      }
      if (settings.redirects.containsKey(to)) {
        throw new IllegalArgumentException(
            "Redirect " + from + " -> " + to + " ends at another redirect; target its destination");
      }
    });
    this.settings = settings;
    var routes = settings.routes;
    this.pages =
        routes.stream()
            .map(route -> route.finished(settings.layout, settings.titleSuffix, routes))
            .toList();
  }

  /// A copy with `change` applied to its settings.
  private SiteDefinition with(Consumer<Settings> change) {
    var copy = new Settings(settings);
    change.accept(copy);
    return new SiteDefinition(copy);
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
    var normalized = PageAddress.of(path).routePath();
    return pages.stream()
        .filter(route -> route.address().routePath().equals(normalized))
        .findFirst();
  }

  /// Returns a site with `routes` and default settings: no base URL, [LinkSpeculation#PRERENDER],
  /// no assets, no fonts and the [#DEFAULT_HEADERS].
  public static SiteDefinition of(SiteRoute... routes) {
    return of(List.of(routes));
  }

  /// Returns a site with `routes`, in iteration order, and default settings.
  public static SiteDefinition of(Collection<SiteRoute> routes) {
    if (routes.isEmpty()) {
      throw new IllegalArgumentException("SiteDefinition must contain at least one route");
    }
    return new SiteDefinition(new Settings(List.copyOf(routes)));
  }

  /// Returns a copy that places the body of every page inside `layout`, replacing any earlier one.
  /// The layout receives the page and all the pages of the site, so it can build a menu and mark
  /// the current page. A page that needs another frame gets it by its path or group.
  @CheckReturnValue
  public SiteDefinition withLayout(PageLayout layout) {
    return with(settings -> settings.layout = Objects.requireNonNull(layout));
  }

  /// Returns a copy that ends the `<title>` of every page with `suffix`, such as `" | Tessera"`,
  /// replacing any earlier one. Labels in navigation and search stay as they are, and a page with
  /// its own [document title][SiteRoute#withDocumentTitle(String)] gets no suffix.
  @CheckReturnValue
  public SiteDefinition withTitleSuffix(String suffix) {
    return with(settings -> settings.titleSuffix = Objects.requireNonNull(suffix));
  }

  /// Returns a copy published at `baseUrl`, such as `URI.create("https://example.com")`. It gives
  /// the site a `sitemap.xml` and each page a `<link rel="canonical">`. A trailing `/` is removed.
  ///
  /// A URL with a path, such as `https://user.github.io/project`, publishes the site in that
  /// directory of its origin. Routes, assets and links keep starting at the site root, as in
  /// `/guide/`, and the compiler adds `/project` to each one it emits: in elements, typed styles,
  /// fonts, scripts, redirects and the search index. Raw HTML, authored CSS text and the source of
  /// your scripts stay as written; a script can read the path from the `data-base-path` attribute
  /// of `<html>`.
  ///
  /// Throws IllegalArgumentException unless the value is an absolute `http` or `https` URI with a
  /// host and no user info, query, or fragment, whose path segments hold only letters, digits and
  /// `_~.-`.
  @CheckReturnValue
  public SiteDefinition withBaseUrl(URI baseUrl) {
    return with(settings -> settings.baseUrl = normalizeBaseUrl(baseUrl));
  }

  /// Returns a copy with the same-site speculation rules added to each page's `<head>`.
  @CheckReturnValue
  public SiteDefinition withLinkSpeculation(LinkSpeculation linkSpeculation) {
    return with(settings -> settings.linkSpeculation = Objects.requireNonNull(linkSpeculation));
  }

  /// Returns a copy with these assets in order. Pass no assets to clear the list.
  @CheckReturnValue
  public SiteDefinition withAssets(Asset... assets) {
    return withAssets(List.of(assets));
  }

  /// Returns a copy that publishes `assets` beside the pages, replacing any earlier assets.
  @CheckReturnValue
  public SiteDefinition withAssets(List<Asset> assets) {
    return with(settings -> settings.assets = List.copyOf(assets));
  }

  /// Returns a copy with these font faces in order. Pass no faces to clear the list.
  @CheckReturnValue
  public SiteDefinition withFonts(FontFace... fonts) {
    return withFonts(List.of(fonts));
  }

  /// Returns a copy with the self-hosted `fonts`, replacing any earlier fonts. Each file is
  /// published like an asset, every page declares each face, and [FontFace#withPreload] selects a
  /// single file to preload on every page.
  @CheckReturnValue
  public SiteDefinition withFonts(List<FontFace> fonts) {
    return with(settings -> settings.fonts = List.copyOf(fonts));
  }

  /// Returns a copy with `icon` as the image browsers show for the site in tabs and bookmarks. The
  /// file is published like an asset and every page links it. One SVG serves every size.
  @CheckReturnValue
  public SiteDefinition withIcon(Asset icon) {
    return with(settings -> settings.icon = Objects.requireNonNull(icon));
  }

  /// Returns a copy that sends `headers` with every page and file, replacing the earlier ones (by
  /// default [#DEFAULT_HEADERS]), such as a `Permissions-Policy`. Pass an empty map to send none. A
  /// `Content-Security-Policy` replaces the one the compiler writes for pages with a browser
  /// bundle, and one that blocks WebAssembly there is reported as a `wasm-policy` warning. Throws
  /// IllegalArgumentException if a name is not an HTTP token or a value holds a line break.
  @CheckReturnValue
  public SiteDefinition withHeaders(SequencedMap<String, String> headers) {
    var checked = new LinkedHashMap<String, String>();
    headers.forEach((name, value) -> {
      if (!HEADER_NAME.matcher(name).matches()) {
        throw new IllegalArgumentException("Invalid response header name: " + name);
      }
      if (value.contains("\n") || value.contains("\r")) {
        throw new IllegalArgumentException("Response header " + name + " holds a line break");
      }
      checked.put(name, value.strip());
    });
    return with(settings -> settings.headers = Collections.unmodifiableSequencedMap(checked));
  }

  /// Replaces the exact paths served by the host application. No files are generated for them.
  /// Throws IllegalArgumentException if a path is also a redirect source.
  @CheckReturnValue
  public SiteDefinition withDynamicRoutes(String... paths) {
    return withDynamicRoutes(List.of(paths));
  }

  /// Replaces the host application's exact paths from a collection, in iteration order.
  @CheckReturnValue
  public SiteDefinition withDynamicRoutes(Collection<String> paths) {
    var endpoints = new LinkedHashSet<String>();
    for (var path : paths) {
      endpoints.add(hostPath(path));
    }
    return with(settings -> settings.dynamicRoutes = Collections.unmodifiableSet(endpoints));
  }

  /// Adds a permanent redirect between exact, root-relative paths. The destination must be a
  /// published page, file or dynamic endpoint, reported as `invalid-redirect` when the site is
  /// compiled. Throws IllegalArgumentException if `from` is already redirected or is a dynamic
  /// route, or if the redirect would chain with another one.
  @CheckReturnValue
  public SiteDefinition withRedirect(String from, String to) {
    var redirects = new LinkedHashMap<>(settings.redirects);
    if (redirects.putIfAbsent(hostPath(from), hostPath(to)) != null) {
      throw new IllegalArgumentException("Duplicate redirect: " + from);
    }
    return with(settings -> settings.redirects = Collections.unmodifiableMap(redirects));
  }

  /// `path`, checked as an [OutputPath] that host rule files can hold verbatim: unreserved URL
  /// characters only.
  private static String hostPath(String path) {
    if (!HOST_PATH.matcher(path).matches()) {
      throw new IllegalArgumentException("Host paths use only letters, digits and _~.-/: " + path);
    }
    return OutputPath.of(path).value();
  }

  /// The pages in declaration order, with the layout and the title suffix of the site.
  public List<SiteRoute> routes() {
    return pages;
  }

  public @Nullable URI baseUrl() {
    return settings.baseUrl;
  }

  public LinkSpeculation linkSpeculation() {
    return settings.linkSpeculation;
  }

  public List<Asset> assets() {
    return settings.assets;
  }

  public List<FontFace> fonts() {
    return settings.fonts;
  }

  public @Nullable Asset icon() {
    return settings.icon;
  }

  public SequencedMap<String, String> headers() {
    return settings.headers;
  }

  public Set<String> dynamicRoutes() {
    return settings.dynamicRoutes;
  }

  public Map<String, String> redirects() {
    return settings.redirects;
  }
}
