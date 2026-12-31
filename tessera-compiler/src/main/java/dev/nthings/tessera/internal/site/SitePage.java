package dev.nthings.tessera.internal.site;

import dev.nthings.tessera.document.PageAddress;
import dev.nthings.tessera.internal.page.PreparedPage;
import dev.nthings.tessera.site.SiteRoute;

/// One prepared page of a site: its route, where that is published under the site's base URL, and
/// the page itself.
record SitePage(SiteRoute route, PageAddress address, PreparedPage prepared) {
  /// The normalized route path.
  String path() {
    return route.address().routePath();
  }
}
