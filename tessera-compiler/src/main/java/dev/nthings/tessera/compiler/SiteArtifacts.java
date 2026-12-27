package dev.nthings.tessera.compiler;

import dev.nthings.tessera.asset.OutputPath;
import dev.nthings.tessera.document.PageAddress;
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

  static final String SITEMAP_PATH = "/sitemap.xml";
  static final String SEARCH_INDEX_PATH = "/search-index.json";
  static final String HEADERS_PATH = "/_headers";
  static final String REDIRECTS_PATH = "/_redirects";
  static final String NOT_FOUND_PATH = "/404.html";
  static final String IMMUTABLE = "public, max-age=31536000, immutable";

  /// The `_headers` rules: `siteHeaders` for `/*`, a year-long immutable cache for each of
  /// `hashedFiles`, and each page's own `pageHeaders`, keyed by route path. A directory holding
  /// only hashed files gets one `dir/*` rule, keeping the file under host rule limits; a hashed
  /// file beside other published files gets its own rule. `publishedFiles` lists every published
  /// URL path, pages included.
  static String generateHeadersFile(
      Map<String, String> siteHeaders,
      Set<String> hashedFiles,
      Set<String> publishedFiles,
      Map<String, Map<String, String>> pageHeaders) {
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
    cached.forEach(path -> rule(sb, path, Map.of("Cache-Control", IMMUTABLE)));
    pageHeaders.forEach((route, headers) ->
        rule(sb, Objects.requireNonNull(PageAddress.of(route).documentUri().getPath()), headers));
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

  /// The `search-index.json` object of one page.
  static String searchEntry(SitePage page) {
    var route = page.route();
    var search = route.search();
    var text = new SearchText(page.prepared());
    var entry = new StringJoiner(",\n    ", "  {\n    ", "\n  }");
    entry.add("\"path\": " + json(page.path()));
    entry.add("\"title\": " + json(search.title()));
    entry.add("\"url\": " + json(route.documentUri().toASCIIString()));
    entry.add("\"text\": " + json(text.introduction()));
    entry.add("\"keywords\": " + array(search.keywords(), SiteArtifacts::json));
    var category = search.category();
    if (category != null) {
      entry.add("\"category\": " + json(category));
    }
    var description = route.searchDescription();
    if (description != null) {
      entry.add("\"description\": " + json(description));
    }
    entry.add(
        "\"headings\": "
            + array(
                page.prepared().headings(),
                heading ->
                    "{\"id\": %s, \"title\": %s, \"level\": %d, \"text\": %s}"
                        .formatted(
                            json(heading.domId()),
                            json(heading.title()),
                            heading.level(),
                            json(text.section(heading)))));
    return entry.toString();
  }

  private static <T> String array(List<T> items, Function<T, String> json) {
    return items.stream().map(json).collect(Collectors.joining(", ", "[", "]"));
  }

  /// `s` as a quoted JSON string.
  static String json(String s) {
    var out = new StringBuilder(s.length() + 8).append('"');
    for (var i = 0; i < s.length(); i++) {
      var c = s.charAt(i);
      switch (c) {
        case '"' -> out.append("\\\"");
        case '\\' -> out.append("\\\\");
        case '\n' -> out.append("\\n");
        case '\r' -> out.append("\\r");
        case '\t' -> out.append("\\t");
        default -> {
          if (c < 0x20) {
            out.append("\\u%04x".formatted((int) c));
          } else {
            out.append(c);
          }
        }
      }
    }
    return out.append('"').toString();
  }
}
