package dev.nthings.tessera.compiler;

import dev.nthings.tessera.document.PageAddress;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
  /// `hashedFiles`, and each page's own `pageHeaders`, keyed by URL path. A directory holding only
  /// hashed files gets one `dir/*` rule, keeping the file under host rule limits; a hashed file
  /// beside other published files gets its own rule. `publishedFiles` lists every published URL
  /// path, pages included.
  static String generateHeadersFile(
      Map<String, String> siteHeaders,
      Set<String> hashedFiles,
      Set<String> publishedFiles,
      Map<String, Map<String, String>> pageHeaders) {
    var sb = new StringBuilder(512);
    if (!siteHeaders.isEmpty()) {
      rule(sb, "/*", siteHeaders);
    }
    var cache = Map.of("Cache-Control", IMMUTABLE);
    // One wildcard per highest directory that publishes nothing but hashed files, however deep
    // the hashed tree below it is, keeps the rule count within host limits.
    var onlyHashed = new HashMap<String, Boolean>();
    var directories = new LinkedHashSet<String>();
    for (var file : hashedFiles) {
      var highest = "";
      var directory = file.substring(0, file.lastIndexOf('/'));
      while (!directory.isEmpty()
          && onlyHashed.computeIfAbsent(
              directory, dir -> onlyHashedUnder(dir, hashedFiles, publishedFiles))) {
        highest = directory;
        directory = directory.substring(0, directory.lastIndexOf('/'));
      }
      if (highest.isEmpty()) {
        rule(sb, file, cache);
      } else if (directories.add(highest)) {
        rule(sb, highest + "/*", cache);
      }
    }
    pageHeaders.forEach((path, headers) -> rule(sb, path, headers));
    return sb.toString();
  }

  private static boolean onlyHashedUnder(
      String directory, Set<String> hashedFiles, Set<String> publishedFiles) {
    var prefix = directory + "/";
    return publishedFiles.stream()
        .filter(path -> path.startsWith(prefix))
        .allMatch(hashedFiles::contains);
  }

  private static void rule(StringBuilder sb, String path, Map<String, String> headers) {
    sb.append(path).append('\n');
    headers.forEach(
        (name, value) -> sb.append("  ").append(name).append(": ").append(value).append('\n'));
  }

  /// Lists each page whose canonical URL is its own absolute URL.
  static String generateSitemapXml(List<PreparedPage> pages, List<PageAddress> addresses) {
    var sb = new StringBuilder(1024);
    sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
    sb.append("<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n");
    for (var i = 0; i < pages.size(); i++) {
      var page = pages.get(i);
      var seo = page.document().seo();
      var url = addresses.get(i).absoluteUrl().orElseThrow();
      if (!seo.includeInSitemap() || !url.equals(page.canonicalUrl())) {
        continue;
      }
      var loc = url.toASCIIString();
      sb.append("  <url>\n");
      sb.append("    <loc>").append(Encode.forXmlContent(loc)).append("</loc>\n");
      if (seo.lastModified() != null) {
        sb.append("    <lastmod>").append(seo.lastModified()).append("</lastmod>\n");
      }
      sb.append("  </url>\n");
    }
    sb.append("</urlset>\n");
    return sb.toString();
  }

  static String generateSearchIndexJson(List<SiteRoute> routes, List<PreparedPage> preparedPages) {
    var sb = new StringBuilder(2048);
    sb.append("[");
    var first = true;
    for (var i = 0; i < routes.size(); i++) {
      var route = routes.get(i);
      var search = route.search();
      if (!search.included()) {
        continue;
      }
      sb.append(first ? "\n" : ",\n");
      first = false;
      var title = search.title();
      sb.append("  {\n");
      sb.append("    \"path\": \"").append(escapeJson(route.path().value())).append("\",\n");
      sb.append("    \"title\": \"").append(escapeJson(title)).append("\"");
      var text = new SearchText(preparedPages.get(i));
      sb.append(",\n    \"url\": \"")
          .append(escapeJson(route.documentUri().toASCIIString()))
          .append('"');
      sb.append(",\n    \"text\": \"").append(escapeJson(text.introduction())).append('"');
      sb.append(",\n    \"keywords\": [");
      for (var j = 0; j < search.keywords().size(); j++) {
        if (j > 0) {
          sb.append(", ");
        }
        sb.append('"').append(escapeJson(search.keywords().get(j))).append('"');
      }
      sb.append(']');
      var category = search.category();
      if (category != null) {
        sb.append(",\n    \"category\": \"").append(escapeJson(category)).append("\"");
      }
      var routeDesc = route.searchDescription();
      if (routeDesc != null) {
        sb.append(",\n    \"description\": \"").append(escapeJson(routeDesc)).append("\"");
      }
      sb.append(",\n    \"headings\": [");
      var headings = preparedPages.get(i).headings();
      for (var j = 0; j < headings.size(); j++) {
        var heading = headings.get(j);
        if (j > 0) {
          sb.append(", ");
        }
        sb.append("{\"id\": \"")
            .append(escapeJson(heading.domId()))
            .append("\", \"title\": \"")
            .append(escapeJson(heading.title()))
            .append("\", \"level\": ")
            .append(heading.level())
            .append(", \"text\": \"")
            .append(escapeJson(text.section(heading)))
            .append('"')
            .append("}");
      }
      sb.append("]\n");
      sb.append("  }");
    }
    sb.append("\n]\n");
    return sb.toString();
  }

  static String escapeJson(String s) {
    var out = new StringBuilder(s.length() + 8);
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
    return out.toString();
  }
}
