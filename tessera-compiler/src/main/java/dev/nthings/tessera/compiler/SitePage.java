package dev.nthings.tessera.compiler;

import dev.nthings.tessera.document.PageAddress;

/// One prepared page of a site: its route, where that is published under the site's base URL, and
/// the page itself.
record SitePage(SiteRoute route, PageAddress address, PreparedPage prepared) {
  /// The normalized route path.
  String path() {
    return route.path().value();
  }
}
