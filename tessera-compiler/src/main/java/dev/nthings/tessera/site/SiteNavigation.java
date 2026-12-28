package dev.nthings.tessera.site;

import dev.nthings.tessera.components.DocPager;
import dev.nthings.tessera.components.Link;
import dev.nthings.tessera.components.SearchPalette;
import dev.nthings.tessera.document.PageAddress;
import java.util.List;
import java.util.Objects;

/// Navigation components derived from a site's routes, such as [SiteDefinition#routes()].
public final class SiteNavigation {

  private SiteNavigation() {}

  /// `SearchPalette` over `routes`, such as [SiteDefinition#routes()], under `group`. Each route
  /// links to its published URL ([SiteRoute#documentUri()]), with its description and path shown
  /// beside it. Set an id or other options on the returned palette.
  public static SearchPalette searchPalette(List<SiteRoute> routes, String group) {
    var palette = SearchPalette.of();
    for (var route : routes) {
      var search = route.search();
      if (!search.included()) {
        continue;
      }
      var href = route.documentUri().toASCIIString();
      var item = SearchPalette.Item.of(href, search.title()).withBadge(route.path().value());
      var description = route.searchDescription();
      palette.item(
          Objects.requireNonNullElse(search.category(), group),
          description != null ? item.withDescription(description) : item);
    }
    return palette;
  }

  /// Previous/next pager around the page at `current`, over the visible routes of its group in
  /// `routes` declaration order. The first route has no previous link and the last has no next
  /// link. Inside a document callback, pass `context.address().orElseThrow()`. Throws
  /// IllegalArgumentException if no route is published at `current`.
  public static DocPager docPager(List<SiteRoute> routes, PageAddress current) {
    var here =
        routes.stream()
            .filter(route -> route.path().value().equals(current.routePath()))
            .findFirst()
            .orElseThrow(() ->
                new IllegalArgumentException("No route registered at " + current.routePath()));
    var group =
        routes.stream()
            .filter(route -> route.navigation().visible())
            .filter(route -> Objects.equals(route.navigation().group(), here.navigation().group()))
            .toList();
    var pager = DocPager.of();
    // -1 for a hidden page, which has no pager links.
    var index = group.indexOf(here);
    if (index > 0) {
      pager.previous(link(group.get(index - 1)));
    }
    if (index >= 0 && index + 1 < group.size()) {
      pager.next(link(group.get(index + 1)));
    }
    return pager;
  }

  private static Link link(SiteRoute route) {
    return new Link(route.documentUri().toASCIIString(), route.navigation().title());
  }
}
