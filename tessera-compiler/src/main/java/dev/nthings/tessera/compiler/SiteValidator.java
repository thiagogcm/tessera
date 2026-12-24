package dev.nthings.tessera.compiler;

import dev.nthings.tessera.core.Diagnostic;
import dev.nthings.tessera.core.Location;
import dev.nthings.tessera.core.TransitionKey;
import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/// Cross-route contracts over prepared page metadata.
final class SiteValidator {
  /// A fragment browsers scroll to the top of the document when no element has it as its id.
  private static final String TOP_FRAGMENT = "top";

  private SiteValidator() {}

  static void validateViewTransitions(List<SitePage> pages, List<Diagnostic> diagnostics) {
    var locationsByKey = new LinkedHashMap<TransitionKey, List<Location>>();
    for (var page : pages) {
      page.prepared()
          .transitionLocations()
          .forEach((key, location) ->
              locationsByKey
                  .computeIfAbsent(key, _ -> new ArrayList<>())
                  .add(CompilationState.atRoute(location, page.path())));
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

  /// Reports each redirect whose target no page, file or endpoint answers.
  static void validateRedirectTargets(
      SiteDefinition site, OutputPaths paths, List<Diagnostic> diagnostics) {
    site.redirects()
        .forEach((from, to) -> {
          if (!paths.claimed().contains(to)) {
            diagnostics.add(
                new Diagnostic(
                    "invalid-redirect",
                    "Invalid redirect from " + from + " to " + to,
                    "Target a published page, asset or dynamic endpoint directly.",
                    Location.ROOT));
          }
        });
  }

  /// Reports each local link that no page, file or endpoint answers, or whose fragment is missing
  /// from the page it leads to. The host serves the not-found page at any unknown URL, so a link
  /// relative to `/404.html` breaks at every other depth and is reported too.
  static void validateLinks(
      SiteDefinition site, List<SitePage> pages, OutputPaths paths, List<Diagnostic> diagnostics) {
    var idsByRoute = new HashMap<SiteRoute, Set<String>>();
    pages.forEach(page -> idsByRoute.put(page.route(), page.prepared().registeredDomIds()));
    for (var page : pages) {
      var source = page.path();
      for (var link : page.prepared().outgoingLinks().entrySet()) {
        var href = link.getKey();
        var location = CompilationState.atRoute(link.getValue(), source);
        var reference = URI.create(href);
        if (source.equals(SiteArtifacts.NOT_FOUND_PATH) && hasRelativePath(reference)) {
          diagnostics.add(
              new Diagnostic(
                  "not-found-relative-link",
                  "The not-found page links to \"" + href + "\" relative to its own URL",
                  "Start the link with / so it resolves from any URL the host serves the page at.",
                  location));
          continue;
        }
        var local = page.address().resolvePath(reference).orElse(null);
        if (local == null) {
          continue;
        }
        var path = site.redirects().getOrDefault(local, local);
        if (!paths.claimed().contains(path)) {
          diagnostics.add(
              new Diagnostic(
                  "missing-route-or-asset",
                  "Route \""
                      + source
                      + "\" references unregistered internal route or asset \""
                      + href
                      + "\"",
                  "Register the destination route or asset, or correct the URL relative to this page's published URL.",
                  location));
          continue;
        }
        var target = paths.route(path);
        var fragment = reference.getFragment();
        if (target != null
            && fragment != null
            && !fragment.isEmpty()
            && !fragment.equalsIgnoreCase(TOP_FRAGMENT)
            && !Objects.requireNonNull(idsByRoute.get(target)).contains(fragment)) {
          diagnostics.add(
              new Diagnostic(
                  "missing-route-fragment",
                  "Route \""
                      + source
                      + "\" links to missing target anchor #"
                      + fragment
                      + " on route \""
                      + target.path()
                      + "\"",
                  "Correct the fragment or add the matching ID to the destination page.",
                  location));
        }
      }
    }
  }

  private static boolean hasRelativePath(URI reference) {
    var path = reference.getRawPath();
    return !reference.isAbsolute()
        && reference.getRawAuthority() == null
        && path != null
        && !path.isEmpty()
        && !path.startsWith("/");
  }
}
