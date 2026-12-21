package dev.nthings.tessera.compiler;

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
      var item = SearchPalette.Item.of(href, search.title()).badge(route.path().value());
      var description = route.searchDescription();
      palette.item(
          Objects.requireNonNullElse(search.category(), group),
          description != null ? item.description(description) : item);
    }
    return palette;
  }

  /// Previous/next pager around the page at `current` in `routes` declaration order. The first
  /// route has no previous link and the last has no next link. Inside a document callback, pass
  /// `context.address().orElseThrow()`. Throws IllegalArgumentException if no route is published at
  /// `current`.
  public static DocPager docPager(List<SiteRoute> routes, PageAddress current) {
    var index = -1;
    for (var i = 0; i < routes.size(); i++) {
      if (routes.get(i).path().value().equals(current.routePath())) {
        index = i;
        break;
      }
    }
    if (index < 0) {
      throw new IllegalArgumentException("No route registered at " + current.routePath());
    }
    var pager = DocPager.of();
    var navigation = routes.get(index).navigation();
    if (!navigation.visible()) {
      return pager;
    }
    for (var i = 0; i < routes.size(); i++) {
      var route = routes.get(i);
      if (!route.navigation().visible()
          || !Objects.equals(navigation.group(), route.navigation().group())) {
        continue;
      }
      if (i < index) {
        pager.previous(link(route));
      } else if (i > index) {
        pager.next(link(route));
        break;
      }
    }
    return pager;
  }

  private static Link link(SiteRoute route) {
    return new Link(route.documentUri().toASCIIString(), route.navigation().title());
  }
}
