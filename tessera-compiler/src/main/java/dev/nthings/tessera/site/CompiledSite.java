package dev.nthings.tessera.site;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.document.PageAddress;
import dev.nthings.tessera.page.CompiledPage;
import dev.nthings.tessera.page.EmbeddedResource;
import dev.nthings.tessera.page.PublicationSizes;
import dev.nthings.tessera.page.PublishedBundle;
import dev.nthings.tessera.page.PublishedWorker;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.SequencedMap;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/// Immutable output of [Compiler][dev.nthings.tessera.compiler.Compiler#compile(SiteDefinition)].
///
/// - `basePath`: the path the site is published under, such as `/project`, or `""` at the root of
///   its origin. The other components name routes and files from the site root, without it.
/// - `pages`: each route path mapped to its HTML document, in route declaration order.
/// - `stylesheets`: the generated CSS files of each route in link order. Look them up in `assets`.
/// - `assets`: each published path mapped to its file: registered assets, stylesheets and page
///   scripts, published browser bundles, `search-index.json`, and `sitemap.xml` when the site has a
///   base URL.
/// - `headers`: deployment response headers keyed by route. Apply them to each HTML response.
/// - `siteHeaders`: the [SiteDefinition#headers()] every response gets.
/// - `redirects`: the declared redirects, each source path mapped to its target.
/// - `bundles`: Web Image resources and triggers in page and mount order.
/// - `workers`: the files of each dedicated worker, in page and declaration order.
/// - `embedded`: the payloads that the pages hold in their HTML, in page order.
/// - `warnings`: the editorial diagnostics in route declaration order, then those of the site.
///
/// The `/_headers` asset holds every rule in the format Cloudflare Pages and Netlify read: the site
/// headers for `/*`, `Cache-Control: public, max-age=31536000, immutable` for the content-hashed
/// files the compiler generates, and each route's own headers.
///
/// [SiteWriter][dev.nthings.tessera.publish.SiteWriter] and
/// [SitePreviewServer][dev.nthings.tessera.publish.SitePreviewServer] publish pages and assets
/// together.
public record CompiledSite(
    String basePath,
    SequencedMap<String, String> pages,
    SequencedMap<String, List<String>> stylesheets,
    SequencedMap<String, Asset> assets,
    Map<String, Map<String, String>> headers,
    SequencedMap<String, String> siteHeaders,
    Map<String, String> redirects,
    List<PublishedBundle> bundles,
    List<PublishedWorker> workers,
    List<EmbeddedResource> embedded,
    List<Diagnostic> warnings) {
  public static final String SITEMAP_PATH = "/sitemap.xml";
  public static final String SEARCH_INDEX_PATH = "/search-index.json";
  public static final String HEADERS_PATH = "/_headers";
  public static final String REDIRECTS_PATH = "/_redirects";

  /// The file with which [SiteWriter][dev.nthings.tessera.publish.SiteWriter] marks a directory as
  /// its own. No page or asset may take it.
  public static final String MARKER_PATH = "/.tessera-site";

  public CompiledSite {
    pages = copy(pages);
    assets = copy(assets);
    var links = new LinkedHashMap<String, List<String>>();
    for (var path : pages.keySet()) {
      var urls = List.copyOf(Objects.requireNonNull(stylesheets.get(path), path));
      for (var url : urls) {
        if (!assets.containsKey(url)) {
          throw new IllegalArgumentException("No stylesheet asset for " + url + " on " + path);
        }
      }
      links.put(path, urls);
    }
    stylesheets = Collections.unmodifiableSequencedMap(links);
    var routeHeaders = new LinkedHashMap<String, Map<String, String>>();
    headers.forEach((route, values) -> routeHeaders.put(route, copy(values)));
    headers = Collections.unmodifiableMap(routeHeaders);
    siteHeaders = copy(siteHeaders);
    redirects = copy(redirects);
    bundles = List.copyOf(bundles);
    workers = List.copyOf(workers);
    embedded = List.copyOf(embedded);
    warnings = List.copyOf(warnings);
  }

  private static <V> SequencedMap<String, V> copy(Map<String, V> map) {
    return Collections.unmodifiableSequencedMap(new LinkedHashMap<>(map));
  }

  @Override
  public String toString() {
    return "CompiledSite[pages="
        + pages.size()
        + ", assets="
        + assets.size()
        + ", redirects="
        + redirects.size()
        + "]";
  }

  /// Generated stylesheet paths for the route, in the same order as its HTML links.
  public List<String> stylesheets(String route) {
    return forRoute(stylesheets, PageAddress.of(route).routePath());
  }

  private static <V> V forRoute(Map<String, V> entries, String path) {
    var value = entries.get(path);
    if (value == null) {
      throw new IllegalArgumentException("No page at route: " + path);
    }
    return value;
  }

  /// Editorial diagnostics for one route in document order. Does not decode the route's styles.
  public List<Diagnostic> warnings(String route) {
    var path = PageAddress.of(route).routePath();
    forRoute(pages, path);
    return warningsFor(path);
  }

  private List<Diagnostic> warningsFor(String path) {
    return warnings.isEmpty()
        ? List.of()
        : warnings.stream().filter(d -> path.equals(d.location().route())).toList();
  }

  /// The HTML, combined CSS in link order and response headers for a single route. Shared assets
  /// belong to this site. Use `pages()` to read just the HTML.
  public CompiledPage page(String route) {
    var path = PageAddress.of(route).routePath();
    var html = forRoute(pages, path);
    var css =
        forRoute(stylesheets, path).stream()
            .map(url -> Objects.requireNonNull(assets.get(url), url).textContent())
            .collect(Collectors.joining("\n"));
    var file = outputPath(path);
    return new CompiledPage(
        html,
        css,
        List.of(),
        headers.getOrDefault(path, Map.of()),
        bundles.stream().filter(bundle -> file.equals(bundle.page())).toList(),
        workers.stream().filter(worker -> file.equals(worker.page())).toList(),
        embedded.stream().filter(payload -> file.equals(payload.page())).toList(),
        warningsFor(path));
  }

  /// The bytes of every published file, including shared assets and deployment metadata.
  public PublicationSizes sizes() {
    var files = new ArrayList<PublicationSizes.File>();
    pages.forEach((route, html) -> files.add(PublicationSizes.File.page(outputPath(route), html)));
    assets.values().forEach(asset -> files.add(PublicationSizes.File.asset(asset)));
    return PublicationSizes.of(files, embedded, bundles, workers);
  }

  private static String outputPath(String route) {
    return PageAddress.of(route).outputPath().value();
  }

  /// The text of `sitemap.xml`, or null when the site has no base URL.
  public @Nullable String sitemapXml() {
    var file = assets.get(SITEMAP_PATH);
    return file == null ? null : file.textContent();
  }

  /// The text of `_headers`, which every compiled site has.
  public String headersFile() {
    return Objects.requireNonNull(assets.get(HEADERS_PATH), HEADERS_PATH).textContent();
  }

  /// The text of `search-index.json`, which every compiled site has.
  public String searchIndexJson() {
    return Objects.requireNonNull(assets.get(SEARCH_INDEX_PATH), SEARCH_INDEX_PATH).textContent();
  }
}
