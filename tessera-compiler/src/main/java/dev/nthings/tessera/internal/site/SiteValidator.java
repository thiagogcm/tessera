package dev.nthings.tessera.internal.site;

import dev.nthings.tessera.css.TransitionKey;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.diagnostic.Location;
import dev.nthings.tessera.document.PageAddress;
import dev.nthings.tessera.internal.css.StyleSheet;
import dev.nthings.tessera.internal.diagnostic.Spelling;
import dev.nthings.tessera.internal.engine.LinkedNode;
import dev.nthings.tessera.internal.foundation.BasePath;
import dev.nthings.tessera.internal.page.PreparedPage;
import dev.nthings.tessera.internal.resource.OutputPaths;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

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
                  .add(page.prepared().locate(location)));
    }
    for (var entry : locationsByKey.entrySet()) {
      var key = entry.getKey();
      var locations = entry.getValue();
      if (locations.size() < 2) {
        var location = locations.getFirst();
        diagnostics.add(
            Diagnostic.error(
                "unshared-transition-key",
                "TransitionKey '"
                    + key.name()
                    + "' declared on route '"
                    + location.route()
                    + "' must appear on at least two distinct routes site-wide to enable cross-document morphing.",
                "Use the same key on the corresponding element of another route, or remove this transition key.",
                location,
                null));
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
                Diagnostic.error(
                    "invalid-redirect",
                    "Invalid redirect from " + from + " to " + to,
                    "Target a published page, asset or dynamic endpoint directly."
                        + Spelling.hint("path", to, paths.claimed()),
                    Location.ROOT,
                    null));
          }
        });
  }

  /// Reports each local link that no page, file or endpoint answers, or whose fragment is missing
  /// from the page it leads to. A relative link can also climb out of a site with a base path. The
  /// host serves the not-found page at any unknown URL, so a link relative to `/404.html` breaks at
  /// every other depth and is reported too.
  static void validateLinks(
      SiteDefinition site, List<SitePage> pages, OutputPaths paths, List<Diagnostic> diagnostics) {
    var idsByPath = new HashMap<String, Set<String>>();
    pages.forEach(page -> idsByPath.put(page.path(), page.prepared().registeredDomIds()));
    // Most links repeat on every page, as in a menu, and these mean the same on each of them.
    var valid = new HashSet<String>();
    for (var page : pages) {
      var source = page.path();
      for (var link : page.prepared().outgoingLinks().entrySet()) {
        var href = link.getKey();
        if (valid.contains(href)) {
          continue;
        }
        var reference = URI.create(href);
        if (source.equals(SiteRoute.NOT_FOUND_PATH) && hasRelativePath(reference)) {
          diagnostics.add(
              Diagnostic.error(
                  "not-found-relative-link",
                  "The not-found page links to \"" + href + "\" relative to its own URL",
                  "Start the link with / so it resolves from any URL the host serves the page at.",
                  page.prepared().locate(link.getValue()),
                  null));
          continue;
        }
        var path = page.address().resolvePath(reference).orElse(null);
        if (path == null ? isLocal(reference) : !paths.claimed().contains(path)) {
          diagnostics.add(
              Diagnostic.error(
                  "missing-route-or-asset",
                  "Route \""
                      + source
                      + "\" references unregistered internal route or asset \""
                      + href
                      + "\"",
                  linkFix(site, path, paths.claimed()),
                  page.prepared().locate(link.getValue()),
                  null));
          continue;
        }
        var target = path == null ? null : paths.page(site.redirects().getOrDefault(path, path));
        var fragment = reference.getFragment();
        if (target != null
            && fragment != null
            && !fragment.isEmpty()
            && !fragment.equalsIgnoreCase(TOP_FRAGMENT)
            && !Objects.requireNonNull(idsByPath.get(target.routePath())).contains(fragment)) {
          diagnostics.add(
              Diagnostic.error(
                  "missing-route-fragment",
                  "Route \""
                      + source
                      + "\" links to missing target anchor #"
                      + fragment
                      + " on route \""
                      + target.routePath()
                      + "\"",
                  "Correct the fragment or add the matching ID to the destination page."
                      + Spelling.hint(
                          "ID",
                          fragment,
                          Objects.requireNonNull(idsByPath.get(target.routePath()))),
                  page.prepared().locate(link.getValue()),
                  null));
        } else if (href.startsWith("/") || reference.isAbsolute()) {
          valid.add(href);
        }
      }
    }
  }

  private static String linkFix(SiteDefinition site, @Nullable String path, Set<String> claimed) {
    if (path == null) {
      return "The link climbs above the site root. Correct it, or write a full URL to leave the site.";
    }
    var basePath = BasePath.of(site.baseUrl());
    if (!basePath.isEmpty() && (path + "/").startsWith(basePath.value() + "/")) {
      return "Leave out "
          + basePath.value()
          + ", which the compiler adds to every link of the site.";
    }
    return "Register the destination route or asset, declare an endpoint of your host with"
        + " withDynamicRoutes, or correct the URL relative to this page's published URL."
        + Spelling.hint("path", path, claimed);
  }

  /// Reports each root-relative image URL that nothing answers. `documentImages` are those of the
  /// document styles and the theme, which are not repeated for the pages.
  static void validateStyleImages(
      Set<String> documentImages,
      List<SitePage> pages,
      OutputPaths paths,
      List<Diagnostic> diagnostics) {
    for (var url : documentImages) {
      // Every page shares these, and any address resolves a root-relative URL alike.
      checkStyleImage(
              url,
              pages.getFirst().address(),
              paths,
              "The theme or the document styles",
              () -> Location.ROOT)
          .ifPresent(diagnostics::add);
    }
    for (var page : pages) {
      var prepared = page.prepared();
      prepared
          .styles()
          .imageUrls()
          .forEach((url, rule) -> {
            if (!documentImages.contains(url)) {
              checkStyleImage(
                      url,
                      page.address(),
                      paths,
                      "A style on route \"" + page.path() + "\"",
                      () -> prepared.locate(styledElement(prepared, rule)))
                  .ifPresent(diagnostics::add);
            }
          });
    }
  }

  private static Optional<Diagnostic> checkStyleImage(
      String url,
      PageAddress address,
      OutputPaths paths,
      String source,
      Supplier<Location> location) {
    URI reference;
    try {
      reference = new URI(url);
    } catch (URISyntaxException invalid) {
      return Optional.of(
          Diagnostic.error(
              "invalid-url",
              source + " loads \"" + url + "\", which is not a valid URI: " + invalid.getReason(),
              "Correct the URL syntax and percent-encode spaces and literal percent signs.",
              location.get(),
              null));
    }
    return address
        .resolvePath(reference)
        .filter(path -> !paths.claimed().contains(path))
        .map(path ->
            Diagnostic.error(
                "missing-route-or-asset",
                source + " loads unregistered image \"" + url + "\"",
                "Register the image as a site asset, or correct the URL passed to CssImage.url."
                    + Spelling.hint("path", path, paths.claimed()),
                location.get(),
                null));
  }

  /// The first element of `page` that `rule` styles directly or as the root of its scope, or the
  /// page itself for a rule no element names, such as keyframes.
  private static Location styledElement(PreparedPage page, StyleSheet.Rule rule) {
    return Stream.of(page.bodyNodes(), page.headNodes())
        .flatMap(List::stream)
        .flatMap(LinkedNode::tags)
        .filter(tag -> {
          var attributes = tag.attributes();
          return List.of(attributes.getOrDefault("class", "").split(" ")).contains(rule.key())
              || rule.key().equals("[data-scope=\"" + attributes.get("data-scope") + "\"]");
        })
        .findFirst()
        .map(LinkedNode.Tag::location)
        .orElse(Location.ROOT);
  }

  /// Whether `reference` names no origin.
  private static boolean isLocal(URI reference) {
    return !reference.isAbsolute() && reference.getRawAuthority() == null;
  }

  private static boolean hasRelativePath(URI reference) {
    var path = reference.getRawPath();
    return isLocal(reference) && path != null && !path.isEmpty() && !path.startsWith("/");
  }
}
