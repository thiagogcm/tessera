package dev.nthings.tessera.rebuild.redux;

import java.net.URI;

/// Resolve the guide's relative Markdown links before Tessera applies the publication path.
final class MarkdownLinks {
  private static final URI GUIDE = URI.create(Catalog.GETTING_STARTED + ".md");

  private MarkdownLinks() {}

  static String resolve(String url) {
    var link = URI.create(url);
    if (link.isAbsolute() || link.getRawAuthority() != null || link.getRawPath().isEmpty()
        || url.startsWith("/img/")) {
      return url;
    }
    var path = GUIDE.resolve(link).getRawPath().replaceFirst("\\.mdx?$", "");
    path = Catalog.normalize(path.replaceFirst("/index$", "/"));
    var query = link.getRawQuery() == null ? "" : "?" + link.getRawQuery();
    var fragment = link.getRawFragment() == null ? "" : "#" + link.getRawFragment();
    var local = Catalog.page(path);
    if (local.isEmpty()) {
      return Catalog.LIVE + path + query + fragment;
    }
    // Only the rebuilt article contains the headings targeted by deep links.
    var target = local.get().path();
    var destination = fragment.isEmpty() || target.equals(Catalog.GETTING_STARTED)
        ? Catalog.href(target)
        : Catalog.LIVE + target;
    return destination + query + fragment;
  }
}
