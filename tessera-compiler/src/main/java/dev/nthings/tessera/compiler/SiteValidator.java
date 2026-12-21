package dev.nthings.tessera.compiler;

import dev.nthings.tessera.core.Diagnostic;
import dev.nthings.tessera.core.Location;
import dev.nthings.tessera.core.TransitionKey;
import dev.nthings.tessera.document.PageAddress;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/// Cross-route contracts over prepared page metadata.
final class SiteValidator {
  /// A fragment browsers scroll to the top of the document when no element has it as its id.
  private static final String TOP_FRAGMENT = "top";

  private SiteValidator() {}

  static void validateViewTransitions(
      Map<String, PreparedPage> preparedByRoute, List<Diagnostic> diagnostics) {
    var locationsByKey = new LinkedHashMap<TransitionKey, List<Location>>();
    for (var entry : preparedByRoute.entrySet()) {
      var route = entry.getKey();
      entry
          .getValue()
          .transitionLocations()
          .forEach((key, location) ->
              locationsByKey
                  .computeIfAbsent(key, _ -> new ArrayList<>())
                  .add(CompilationState.atRoute(location, route)));
    }
    for (var entry : locationsByKey.entrySet()) {
      var key = entry.getKey();
      var locations = entry.getValue();
      if (locations.size() < 2) {
        var location = locations.getFirst();
        diagnostics.add(
            new Diagnostic(
                "unshared-transition-key",
                "TransitionKey '"
                    + key.name()
                    + "' declared on route '"
                    + location.route()
                    + "' must appear on at least two distinct routes site-wide to enable cross-document morphing.",
                "Use the same key on the corresponding element of another route, or remove this transition key.",
                location));
      }
    }
  }

  /// Reports each relative link of `page`, the not-found page: the host serves it at any unknown
  /// URL, so a link relative to `/404.html` breaks at every other depth.
  static void validateNotFoundLinks(PreparedPage page, List<Diagnostic> diagnostics) {
    for (var link : page.outgoingLinks().entrySet()) {
      var href = link.getKey();
      var reference = URI.create(href);
      var path = reference.getRawPath();
      if (!reference.isAbsolute()
          && reference.getRawAuthority() == null
          && path != null
          && !path.isEmpty()
          && !path.startsWith("/")) {
        diagnostics.add(
            new Diagnostic(
                "not-found-relative-link",
                "The not-found page links to \"" + href + "\" relative to its own URL",
                "Start the link with / so it resolves from any URL the host serves the page at.",
                CompilationState.atRoute(link.getValue(), SiteArtifacts.NOT_FOUND_PATH)));
      }
    }
  }

  static void validateSiteLinks(
      SiteDefinition site,
      Map<String, PreparedPage> preparedByRoute,
      Set<String> assetPaths,
      List<Diagnostic> diagnostics) {
    var publishedPages = new LinkedHashMap<String, PreparedPage>();
    preparedByRoute.forEach((route, page) -> {
      publishedPages.put(route, page);
      publishedPages.put(SiteRoute.outputUrlPathFor(route), page);
    });
    Predicate<String> published =
        path ->
            assetPaths.contains(path) || publishedPages.containsKey(SiteRoute.normalizePath(path));
    var endpoints = new LinkedHashSet<>(site.dynamicRoutes());
    endpoints.addAll(site.redirects().keySet());
    for (var path : endpoints) {
      if (published.test(path)
          || (site.dynamicRoutes().contains(path) && site.redirects().containsKey(path))) {
        diagnostics.add(
            new Diagnostic(
                "host-route-conflict",
                "Host path is already registered: " + path,
                "Give each page, file, endpoint and redirect its own path.",
                Location.ROOT));
      }
    }
    site.redirects()
        .forEach((from, to) -> {
          if (site.redirects().containsKey(to)
              || (!site.dynamicRoutes().contains(to) && !published.test(to))) {
            diagnostics.add(
                new Diagnostic(
                    "invalid-redirect",
                    "Invalid redirect from " + from + " to " + to,
                    "Target a published page, asset or dynamic endpoint directly.",
                    Location.ROOT));
          }
        });
    for (var entry : preparedByRoute.entrySet()) {
      var sourceRoute = entry.getKey();
      var sourcePage = entry.getValue();
      var base = PageAddress.of(sourceRoute);
      var origin = site.baseUrl();
      if (origin != null) {
        base = base.withBaseUrl(origin);
      }

      for (var link : sourcePage.outgoingLinks().entrySet()) {
        var href = link.getKey();
        var location = CompilationState.atRoute(link.getValue(), sourceRoute);
        var reference = URI.create(href);
        var local = base.resolvePath(reference);
        if (local.isPresent()) {
          var path = local.orElseThrow();
          var rawPath = site.redirects().getOrDefault(path, path);
          var fragment = reference.getFragment();
          if (assetPaths.contains(rawPath) || site.dynamicRoutes().contains(rawPath)) {
            continue;
          }
          var targetRoute = SiteRoute.normalizePath(rawPath);

          var targetPage = publishedPages.get(targetRoute);
          if (targetPage == null) {
            diagnostics.add(
                new Diagnostic(
                    "missing-route-or-asset",
                    "Route \""
                        + sourceRoute
                        + "\" references unregistered internal route or asset \""
                        + href
                        + "\"",
                    "Register the destination route or asset, or correct the URL relative to this page's published URL.",
                    location));
            continue;
          }
          if (fragment != null
              && !fragment.isEmpty()
              && !fragment.equalsIgnoreCase(TOP_FRAGMENT)
              && !targetPage.registeredDomIds().contains(fragment)) {
            diagnostics.add(
                new Diagnostic(
                    "missing-route-fragment",
                    "Route \""
                        + sourceRoute
                        + "\" links to missing target anchor #"
                        + fragment
                        + " on route \""
                        + targetRoute
                        + "\"",
                    "Correct the fragment or add the matching ID to the destination page.",
                    location));
          }
        }
      }
    }
  }
}
