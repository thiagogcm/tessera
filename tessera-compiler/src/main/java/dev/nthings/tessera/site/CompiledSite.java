package dev.nthings.tessera.site;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.document.PageAddress;
import dev.nthings.tessera.page.CompiledPage;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.SequencedMap;
import org.jspecify.annotations.Nullable;

/// Immutable output of [Compiler][dev.nthings.tessera.compiler.Compiler#compile(SiteDefinition)].
///
/// - `pages`: each route path mapped to its HTML document, in route declaration order.
/// - `css`: the stylesheet every page shares, which is also one of the `assets`.
/// - `assets`: each published URL path mapped to its file: registered assets, the shared stylesheet
///   and page scripts, published browser bundles, `search-index.json`, and `sitemap.xml` when the
///   site has a base URL.
/// - `headers`: deployment response headers keyed by route. Apply them to each HTML response.
/// - `siteHeaders`: the [SiteDefinition#headers()] every response gets.
/// - `redirects`: the declared redirects, each source path mapped to its target.
///
/// The `/_headers` asset holds every rule in the format Cloudflare Pages and Netlify read: the site
/// headers for `/*`, `Cache-Control: public, max-age=31536000, immutable` for the content-hashed
/// files the compiler generates, and each route's own headers.
///
/// [SiteWriter][dev.nthings.tessera.publish.SiteWriter] and
/// [SitePreviewServer][dev.nthings.tessera.publish.SitePreviewServer] publish pages and assets
/// together.
public record CompiledSite(
    SequencedMap<String, String> pages,
    String css,
    SequencedMap<String, Asset> assets,
    Map<String, Map<String, String>> headers,
    SequencedMap<String, String> siteHeaders,
    Map<String, String> redirects) {
  public static final String SITEMAP_PATH = "/sitemap.xml";
  public static final String SEARCH_INDEX_PATH = "/search-index.json";
  public static final String HEADERS_PATH = "/_headers";
  public static final String REDIRECTS_PATH = "/_redirects";

  public CompiledSite {
    pages = copy(pages);
    Objects.requireNonNull(css);
    assets = copy(assets);
    var routeHeaders = new LinkedHashMap<String, Map<String, String>>();
    headers.forEach((route, values) -> routeHeaders.put(route, copy(values)));
    headers = Collections.unmodifiableMap(routeHeaders);
    siteHeaders = copy(siteHeaders);
    redirects = copy(redirects);
  }

  private static <V> SequencedMap<String, V> copy(Map<String, V> map) {
    return Collections.unmodifiableSequencedMap(new LinkedHashMap<>(map));
  }

  @Override
  public String toString() {
    return "CompiledSite[pages="
        + pages.size()
        + ", cssChars="
        + css.length()
        + ", assets="
        + assets.size()
        + ", redirects="
        + redirects.size()
        + "]";
  }

  /// The HTML and response headers for a single route. Shared assets belong to this site.
  public CompiledPage page(String route) {
    var path = PageAddress.of(route).routePath();
    var html = pages.get(path);
    if (html == null) {
      throw new IllegalArgumentException("No page at route: " + path);
    }
    return new CompiledPage(html, css, List.of(), headers.getOrDefault(path, Map.of()));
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
