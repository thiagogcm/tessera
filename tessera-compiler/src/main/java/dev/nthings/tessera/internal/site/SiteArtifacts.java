package dev.nthings.tessera.internal.site;

import dev.nthings.tessera.asset.OutputPath;
import dev.nthings.tessera.document.PageAddress;
import dev.nthings.tessera.internal.foundation.BasePath;
import dev.nthings.tessera.internal.resource.Json;
import dev.nthings.tessera.site.CompiledSite;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.StringJoiner;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.owasp.encoder.Encode;

/// Serializes sitemap and search metadata.
final class SiteArtifacts {
  private SiteArtifacts() {}

  static final String IMMUTABLE = "public, max-age=31536000, immutable";

  /// The `_redirects` rules. A host matches a source against its own files, while the browser gets
  /// the target, which is under `basePath`.
  static String generateRedirectsFile(Map<String, String> redirects, BasePath basePath) {
    var rules = new StringBuilder();
    redirects.forEach(
        (from, to) -> rules.append(from).append(' ').append(basePath.url(to)).append(" 301\n"));
    return rules.toString();
  }

  /// The `_headers` rules: `siteHeaders` for `/*`, a year-long immutable cache for each of
  /// `hashedFiles`, and each page's own `headers`, keyed by route path. A directory holding only
  /// hashed files gets one `dir/*` rule, keeping the file under host rule limits; a hashed file
  /// beside other published files gets its own rule. `publishedFiles` lists every published URL
  /// path, pages included.
  static String generateHeadersFile(
      Map<String, String> siteHeaders,
      Set<String> hashedFiles,
      Set<String> publishedFiles,
      Map<String, CompiledSite.Route> pages) {
    var sb = new StringBuilder(512);
    if (!siteHeaders.isEmpty()) {
      rule(sb, "/*", siteHeaders);
    }
    // One wildcard per highest directory that publishes nothing but hashed files, however deep
    // the hashed tree below it is, keeps the rule count within host limits.
    var mixed = new HashSet<OutputPath>();
    for (var path : publishedFiles) {
      if (!hashedFiles.contains(path)) {
        mixed.addAll(OutputPath.of(path).parents());
      }
    }
    var cached = new LinkedHashSet<String>();
    for (var file : hashedFiles) {
      cached.add(
          OutputPath.of(file).parents().stream()
              .filter(directory -> !mixed.contains(directory))
              .findFirst()
              .map(directory -> directory + "/*")
              .orElse(file));
    }
    // Cloudflare Pages drops the rules past its limit, and a page needs its policy more than a
    // file needs its cache.
    pages.forEach((route, page) -> {
      if (!page.headers().isEmpty()) {
        rule(
            sb,
            Objects.requireNonNull(PageAddress.of(route).documentUri().getPath()),
            page.headers());
      }
    });
    cached.forEach(path -> rule(sb, path, Map.of("Cache-Control", IMMUTABLE)));
    return sb.toString();
  }

  private static void rule(StringBuilder sb, String path, Map<String, String> headers) {
    sb.append(path).append('\n');
    headers.forEach(
        (name, value) -> sb.append("  ").append(name).append(": ").append(value).append('\n'));
  }

  /// Lists each page whose canonical URL is its own absolute URL.
  static String generateSitemapXml(List<SitePage> pages) {
    var sb = new StringBuilder(1024);
    sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
    sb.append("<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n");
    for (var page : pages) {
      var seo = page.route().document().seo();
      var url = page.address().absoluteUrl().orElseThrow();
      if (!seo.includeInSitemap() || !url.equals(page.prepared().canonicalUrl())) {
        continue;
      }
      sb.append("  <url>\n");
      sb.append("    <loc>").append(Encode.forXmlContent(url.toASCIIString())).append("</loc>\n");
      if (seo.lastModified() != null) {
        sb.append("    <lastmod>").append(seo.lastModified()).append("</lastmod>\n");
      }
      sb.append("  </url>\n");
    }
    sb.append("</urlset>\n");
    return sb.toString();
  }

  /// The `search-index.json` object of one page, whose URL the search script opens as it is.
  static String searchEntry(SitePage page, BasePath basePath) {
    var route = page.route();
    var search = route.search();
    var text = new SearchText(page.prepared());
    var entry = new StringJoiner(",\n    ", "  {\n    ", "\n  }");
    entry.add("\"path\": " + Json.string(page.path()));
    entry.add("\"title\": " + Json.string(search.title()));
    entry.add("\"url\": " + Json.string(basePath.url(route.path())));
    entry.add("\"text\": " + Json.string(text.introduction()));
    entry.add("\"keywords\": " + array(search.keywords(), Json::string));
    var category = search.category();
    if (category != null) {
      entry.add("\"category\": " + Json.string(category));
    }
    var description = route.searchDescription();
    if (description != null) {
      entry.add("\"description\": " + Json.string(description));
    }
    entry.add(
        "\"headings\": "
            + array(
                page.prepared().headings(),
                heading ->
                    "{\"id\": %s, \"title\": %s, \"level\": %d, \"text\": %s}"
                        .formatted(
                            Json.string(heading.domId()),
                            Json.string(heading.title()),
                            heading.level(),
                            Json.string(text.section(heading)))));
    return entry.toString();
  }

  private static <T> String array(List<T> items, Function<T, String> json) {
    return items.stream().map(json).collect(Collectors.joining(", ", "[", "]"));
  }
}
