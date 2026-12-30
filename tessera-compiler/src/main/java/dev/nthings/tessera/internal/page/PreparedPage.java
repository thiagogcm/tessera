package dev.nthings.tessera.internal.page;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.asset.OutputMode;
import dev.nthings.tessera.compiler.PublicationSizes.Bundle;
import dev.nthings.tessera.css.TransitionKey;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.diagnostic.Location;
import dev.nthings.tessera.document.PageAddress;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.document.ScriptModule;
import dev.nthings.tessera.internal.css.StyleSheet;
import dev.nthings.tessera.internal.engine.LinkedNode;
import dev.nthings.tessera.internal.page.SizeMeter.PageSizes;
import dev.nthings.tessera.internal.resource.BundlePublication;
import dev.nthings.tessera.internal.resource.BundlePublication.File;
import dev.nthings.tessera.internal.resource.PageResources;
import dev.nthings.tessera.page.PageDocument;
import java.net.URI;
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
/// - `workers`: dedicated module entries declared on this page
/// - `bundleAssets`: the files of the page's Wasm bundles, `bundleBootstrap` included
/// - `bundleBootstrap`: the module that starts the page's Wasm mounts, or null without any
/// - `sizes`: measurements collected while preparing and writing this page, or null when disabled
public record PreparedPage(
    PageDocument document,
    @Nullable PageAddress address,
    @Nullable URI canonicalUrl,
    String schemeOrder,
    StyleSheet styles,
    List<LinkedNode<String>> bodyNodes,
    List<LinkedNode<String>> headNodes,
    Set<String> registeredDomIds,
    Map<String, Location> outgoingLinks,
    Map<TransitionKey, Location> transitionLocations,
    List<PageHeading> headings,
    List<PageScript> scripts,
    List<ScriptModule> workers,
    List<Bundle> bundles,
    List<Asset> dependencies,
    List<Asset> bundleAssets,
    @Nullable File bundleBootstrap,
    List<Diagnostic> warnings,
    @Nullable PageSizes sizes) {

  /// `location` of this page's expansion, with the page's route and title.
  public Location locate(Location location) {
    return PageCompiler.locate(location, document, address);
  }

  /// The deployment headers of this page. Under external output, a page with a bundle gets the
  /// bundle policy, which allows its import map by hash. Under inline output, a page that runs any
  /// code gets the policy it needs.
  public Map<String, String> responseHeaders(OutputMode mode, PageResources resources) {
    var policy =
        switch (mode) {
          case OutputMode.Inline() ->
              bundleBootstrap == null && scripts.isEmpty() && workers.isEmpty()
                  ? null
                  : BundlePublication.INLINE_CSP;
          case OutputMode.External _ ->
              bundleBootstrap == null
                  ? null
                  : BundlePublication.policy(resources.importMap(scripts, workers));
        };
    return policy == null ? Map.of() : Map.of("Content-Security-Policy", policy);
  }
}
