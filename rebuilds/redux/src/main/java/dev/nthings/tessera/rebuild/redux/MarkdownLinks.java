package dev.nthings.tessera.rebuild.redux;

import java.net.URI;

final class MarkdownLinks {
  private MarkdownLinks() {}

  static String resolve(String url) {
    if (url.startsWith("http://")
        || url.startsWith("https://")
        || url.startsWith("mailto:")
        || url.startsWith("#")
        || url.startsWith("/img/")) {
      return url;
    }
    var hash = "";
    var path = url;
    var hashAt = url.indexOf('#');
    if (hashAt >= 0) {
      hash = url.substring(hashAt);
      path = url.substring(0, hashAt);
    }
    if (path.isEmpty()) {
      return url;
    }
    var resolved = resolvePath(path);
    var match = Catalog.page(resolved);
    if (match.isPresent()) {
      resolved = match.get().path();
      var local = Catalog.href(resolved);
      if (!hash.isEmpty() && !resolved.equals(Catalog.GETTING_STARTED)) {
        return Catalog.LIVE + local.replaceAll("/$", "") + hash;
      }
      return local + hash;
    }
    if (resolved.startsWith("/")) {
      return Catalog.LIVE + resolved + hash;
    }
    return url;
  }

  private static String resolvePath(String path) {
    var cleaned = path;
    if (cleaned.endsWith(".md") || cleaned.endsWith(".mdx")) {
      cleaned = cleaned.substring(0, cleaned.lastIndexOf('.'));
    }
    if (cleaned.startsWith("/")) {
      return Catalog.normalize(cleaned);
    }
    var base = URI.create("/introduction/getting-started.md");
    var joined = base.resolve(cleaned).getPath();
    if (joined.endsWith("/index")) {
      joined = joined.substring(0, joined.length() - "/index".length());
      if (joined.isEmpty()) {
        joined = "/";
      }
    }
    if (joined.endsWith("/FAQ") || joined.equals("/FAQ")) {
      return "/faq";
    }
    if (joined.startsWith("/faq/")) {
      var rest = joined.substring("/faq/".length());
      return "/faq/" + rest.toLowerCase();
    }
    if (joined.equals("/usage") || joined.equals("/usage/index")) {
      return "/usage";
    }
    return Catalog.normalize(joined);
  }
}
