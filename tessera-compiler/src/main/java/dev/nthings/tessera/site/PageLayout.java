package dev.nthings.tessera.site;

import dev.nthings.tessera.core.Content;
import java.util.List;

/// What every page of a site shows around its own body, such as a header, a menu and a footer. Set
/// it with [SiteDefinition#withLayout(PageLayout)].
///
/// ```java
/// static Content layout(SiteRoute page, List<SiteRoute> pages) {
///   var menu = nav().ariaLabel("Pages");
///   for (var other : pages) {
///     menu.child(a(other.path(), other.navigation().label())
///         .onlyIf(other == page, link -> link.ariaCurrent(AriaCurrent.PAGE)));
///   }
///   return fragment(header(menu), page.document().body());
/// }
/// ```
@FunctionalInterface
public interface PageLayout {

  /// Returns the body of `page` inside the layout. `pages` holds every page of the site as it was
  /// given to [SiteDefinition#of(SiteRoute...)], in that order, and `page` is one of them. The
  /// compiler lays out pages concurrently, so keep no state between calls.
  Content wrap(SiteRoute page, List<SiteRoute> pages);
}
