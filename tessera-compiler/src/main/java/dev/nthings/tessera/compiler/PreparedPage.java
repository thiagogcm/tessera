package dev.nthings.tessera.compiler;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.compiler.BundlePublication.File;
import dev.nthings.tessera.css.TransitionKey;
import dev.nthings.tessera.diagnostic.Location;
import dev.nthings.tessera.document.PageAddress;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.internal.authoring.BundledBehavior;
import dev.nthings.tessera.internal.css.StyleSheet;
import dev.nthings.tessera.internal.view.LinkedNode;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/// A page that has been laid out and validated but not yet painted to HTML. Site compilation uses
/// it to check links across pages and to merge stylesheets before painting.
///
/// - `address`: where the page is published, or null for a standalone page
/// - `canonicalUrl`: the URL for `<link rel="canonical">` and `og:url`: the document's own, else
///   the absolute URL of the page's address, else null
/// - `registeredDomIds`: DOM ids declared on this page, for checking fragment links across pages
/// - `outgoingLinks` and `transitionLocations`: the first authoring location of each outgoing URL
///   and transition key; [#locate(Location)] adds the page to one of them
/// - `headings`: navigation headings, in registration order
/// - `scripts`: page scripts, in contribution order
/// - `bundleAssets`: the files of the page's Wasm bundles, `bundleBootstrap` included
/// - `bundleBootstrap`: the module that starts the page's Wasm mounts, or null without any
record PreparedPage(
    PageDocument document,
    @Nullable PageAddress address,
    @Nullable URI canonicalUrl,
    StyleSheet styles,
    List<LinkedNode<String>> bodyNodes,
    List<LinkedNode<String>> headNodes,
    Set<String> registeredDomIds,
    Map<String, Location> outgoingLinks,
    Map<TransitionKey, Location> transitionLocations,
    List<PageHeading> headings,
    List<PageScript> scripts,
    List<Asset> bundleAssets,
    @Nullable File bundleBootstrap) {

  /// Restores the scheme `tessera-color-scheme.js` saved, before the body paints. A module script
  /// runs only after parsing, too late to avoid a flash of the system scheme.
  private static final String RESTORE_COLOR_SCHEME =
      "try{var s=localStorage.getItem(\"tessera-color-scheme\");"
          + "if(s===\"light\"||s===\"dark\")document.documentElement.dataset.colorScheme=s}"
          + "catch(e){}";

  /// `location` of this page's expansion, with the page's route and title.
  Location locate(Location location) {
    return PageCompiler.locate(location, document, address);
  }

  /// The inline scripts Tessera writes into the page's head under any output, by source, with their
  /// types: the import map, which must precede every module script, and the saved color scheme.
  Map<String, String> inlineScripts(HtmlWriter.Resources resources) {
    var inline = new LinkedHashMap<String, String>();
    var importMap = resources.importMap(scripts);
    if (importMap != null) {
      inline.put(importMap, "importmap");
    }
    var toggle = BundledBehavior.COLOR_SCHEME.element().tagName();
    if (scripts.stream().anyMatch(script -> script.id().equals(toggle))) {
      inline.put(RESTORE_COLOR_SCHEME, "text/javascript");
    }
    return inline;
  }

  /// The deployment headers of this page. Under external output, a page with a bundle gets the
  /// bundle policy, which allows its inline scripts by hash. Under inline output, a page that runs
  /// any code gets the policy it needs.
  Map<String, String> responseHeaders(OutputMode mode, HtmlWriter.Resources resources) {
    var policy =
        switch (mode) {
          case OutputMode.Inline() ->
              bundleBootstrap == null && scripts.isEmpty() ? null : BundlePublication.INLINE_CSP;
          case OutputMode.External _ ->
              bundleBootstrap == null
                  ? null
                  : BundlePublication.policy(inlineScripts(resources).keySet());
        };
    return policy == null ? Map.of() : Map.of("Content-Security-Policy", policy);
  }
}
