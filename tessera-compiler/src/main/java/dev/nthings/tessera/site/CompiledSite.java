package dev.nthings.tessera.site;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.document.PageAddress;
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
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/// Immutable output of [Compiler][dev.nthings.tessera.compiler.Compiler#compile(SiteDefinition)].
///
/// `basePath` is the prefix under which the site is published, such as `/project` or the empty
/// string at the origin root. Pages are keyed by normalized route path without this prefix, in
/// declaration order. Each route owns its response headers and ordered references to shared assets.
/// Site headers apply to every response. Redirects map source paths to targets.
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
    SequencedMap<String, Route> pages,
    SequencedMap<String, Asset> assets,
    SequencedMap<String, String> siteHeaders,
    Map<String, String> redirects,
    List<Diagnostic> siteWarnings) {

  /// One document, with its stylesheet paths in link order and its resources in publication order.
  public record Route(
      String html,
      List<String> stylesheets,
      Map<String, String> headers,
      List<PublishedBundle> bundles,
      List<PublishedWorker> workers,
      List<EmbeddedResource> embedded,
      List<Diagnostic> warnings) {
    public Route {
      Objects.requireNonNull(html);
      stylesheets = List.copyOf(stylesheets);
      headers = copy(headers);
      bundles = List.copyOf(bundles);
      workers = List.copyOf(workers);
      embedded = List.copyOf(embedded);
      warnings = List.copyOf(warnings);
    }
  }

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
    for (var entry : pages.entrySet()) {
      for (var url : entry.getValue().stylesheets()) {
        if (!assets.containsKey(url)) {
          throw new IllegalArgumentException(
              "No stylesheet asset for " + url + " on " + entry.getKey());
        }
      }
    }
    siteHeaders = copy(siteHeaders);
    redirects = copy(redirects);
    siteWarnings = List.copyOf(siteWarnings);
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

  /// Looks up a route without reading its assets.
  public Route page(String route) {
    var path = PageAddress.of(route).routePath();
    var page = pages.get(path);
    if (page == null) {
      throw new IllegalArgumentException("No page at route: " + path);
    }
    return page;
  }

  /// Decodes and joins this route's stylesheets in link order.
  public String css(String route) {
    return page(route).stylesheets().stream()
        .map(url -> Objects.requireNonNull(assets.get(url)).textContent())
        .collect(Collectors.joining("\n"));
  }

  /// Editorial diagnostics in route declaration order, followed by site-wide diagnostics.
  public List<Diagnostic> warnings() {
    return Stream.concat(
            pages.values().stream().flatMap(page -> page.warnings().stream()),
            siteWarnings.stream())
        .toList();
  }

  /// The bytes of every published file, including shared assets and deployment metadata.
  public PublicationSizes sizes() {
    var files = new ArrayList<PublicationSizes.File>();
    pages.forEach(
        (route, page) -> files.add(PublicationSizes.File.page(outputPath(route), page.html())));
    assets.values().forEach(asset -> files.add(PublicationSizes.File.asset(asset)));
    return PublicationSizes.of(
        files,
        pages.values().stream().flatMap(page -> page.embedded().stream()).toList(),
        pages.values().stream().flatMap(page -> page.bundles().stream()).toList(),
        pages.values().stream().flatMap(page -> page.workers().stream()).toList());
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
