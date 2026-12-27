package dev.nthings.tessera.compiler;

import static dev.nthings.tessera.compiler.SiteArtifacts.HEADERS_PATH;
import static dev.nthings.tessera.compiler.SiteArtifacts.SEARCH_INDEX_PATH;
import static dev.nthings.tessera.compiler.SiteArtifacts.SITEMAP_PATH;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.document.PageAddress;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.SequencedMap;
import org.jspecify.annotations.Nullable;

/// The output of [Compiler#compile(SiteDefinition)].
///
/// - `pages`: each route path mapped to its HTML document, in route declaration order.
/// - `css`: the stylesheet every page shares, which is also one of the `assets`.
/// - `assets`: each published URL path mapped to its file: registered assets, the shared stylesheet
///   and page scripts, published browser bundles, `search-index.json`, and `sitemap.xml` when the
///   site has a base URL.
/// - `headers`: deployment response headers keyed by route. Apply them to each HTML response.
/// - `siteHeaders`: the [SiteDefinition#headers()] every response gets.
///
/// The `/_headers` asset holds every rule in the format Cloudflare Pages and Netlify read: the site
/// headers for `/*`, `Cache-Control: public, max-age=31536000, immutable` for the content-hashed
/// files the compiler generates, and each route's own headers.
///
/// [SiteWriter] and [SitePreviewServer] publish pages and assets together.
public final class CompiledSite {
  private final SequencedMap<String, String> pages;
  private final String css;
  private final SequencedMap<String, Asset> assets;
  private final Map<String, Map<String, String>> headers;
  private final SequencedMap<String, String> siteHeaders;
  private final Map<String, String> redirects;

  /// Takes over the given collections as they are.
  CompiledSite(
      SequencedMap<String, String> pages,
      String css,
      SequencedMap<String, Asset> assets,
      Map<String, Map<String, String>> headers,
      SequencedMap<String, String> siteHeaders,
      Map<String, String> redirects) {
    this.pages = Collections.unmodifiableSequencedMap(pages);
    this.css = css;
    this.assets = Collections.unmodifiableSequencedMap(assets);
    this.headers = Collections.unmodifiableMap(headers);
    this.siteHeaders = siteHeaders;
    this.redirects = redirects;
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

  public SequencedMap<String, String> pages() {
    return pages;
  }

  public String css() {
    return css;
  }

  public SequencedMap<String, Asset> assets() {
    return assets;
  }

  public Map<String, Map<String, String>> headers() {
    return headers;
  }

  public SequencedMap<String, String> siteHeaders() {
    return siteHeaders;
  }

  public Map<String, String> redirects() {
    return redirects;
  }
}
