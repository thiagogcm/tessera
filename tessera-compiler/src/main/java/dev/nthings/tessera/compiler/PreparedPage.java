package dev.nthings.tessera.compiler;

import dev.nthings.tessera.compiler.BundlePublication.File;
import dev.nthings.tessera.core.Location;
import dev.nthings.tessera.core.TransitionKey;
import dev.nthings.tessera.css.Theme;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.internal.css.StyleSheet;
import dev.nthings.tessera.internal.view.LinkedNode;
import java.net.URI;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/// A page that has been laid out and validated but not yet painted to HTML. Site compilation uses
/// it to check links across pages and to merge stylesheets before painting.
final class PreparedPage {
  private final PageDocument document;
  private final StyleSheet styles;
  private final List<LinkedNode<String>> bodyNodes;
  private final List<LinkedNode<String>> headNodes;
  private final Set<String> registeredDomIds;
  private final Map<String, Location> outgoingLinks;
  private final Map<TransitionKey, Location> transitionLocations;
  private final List<PageHeading> headings;
  private final List<PageScript> behaviors;
  private final List<Asset> bundleAssets;
  private final @Nullable File bundleBootstrap;
  private final @Nullable URI canonicalUrl;

  PreparedPage(
      PageDocument document,
      StyleSheet styles,
      List<LinkedNode<String>> bodyNodes,
      Set<String> registeredDomIds,
      Map<String, Location> outgoingLinks,
      Map<TransitionKey, Location> transitionLocations,
      List<LinkedNode<String>> headNodes,
      List<PageHeading> headings,
      List<PageScript> behaviors,
      List<Asset> bundleAssets,
      @Nullable File bundleBootstrap,
      @Nullable URI canonicalUrl) {
    this.document = document;
    // Taken over as is: the compilation that produced them is finished and discarded, and its ids
    // and transitions are already read-only views.
    this.styles = styles;
    this.bodyNodes = bodyNodes;
    this.headNodes = headNodes;
    this.registeredDomIds = registeredDomIds;
    this.outgoingLinks = Collections.unmodifiableMap(outgoingLinks);
    this.transitionLocations = transitionLocations;
    this.headings = headings;
    this.behaviors = behaviors;
    this.bundleAssets = bundleAssets;
    this.bundleBootstrap = bundleBootstrap;
    this.canonicalUrl = canonicalUrl;
  }

  PageDocument document() {
    return document;
  }

  List<LinkedNode<String>> bodyNodes() {
    return bodyNodes;
  }

  List<LinkedNode<String>> headNodes() {
    return headNodes;
  }

  /// DOM ids declared on this page, for checking fragment links across pages.
  Set<String> registeredDomIds() {
    return registeredDomIds;
  }

  /// The first authoring location of each outgoing URL, for cross-route diagnostics.
  Map<String, Location> outgoingLinks() {
    return outgoingLinks;
  }

  /// The first authoring location of each transition key on this page.
  Map<TransitionKey, Location> transitionLocations() {
    return transitionLocations;
  }

  /// Navigation headings registered while the page was built, in registration order.
  List<PageHeading> headings() {
    return headings;
  }

  /// Page scripts registered on this page, in contribution order.
  List<PageScript> scripts() {
    return behaviors;
  }

  List<Asset> bundleAssets() {
    return bundleAssets;
  }

  @Nullable File bundleBootstrap() {
    return bundleBootstrap;
  }

  /// The URL for `<link rel="canonical">` and `og:url`: the document's own, else the absolute URL
  /// of the page's address, else none.
  @Nullable URI canonicalUrl() {
    return canonicalUrl;
  }

  /// The deployment headers of this page. Under external output, a page with a bundle gets the
  /// bundle policy, which allows its import map by hash. Under inline output, a page that runs any
  /// code gets the policy it needs.
  Map<String, String> responseHeaders(OutputMode mode, HtmlWriter.Resources resources) {
    var policy =
        switch (mode) {
          case OutputMode.Inline() ->
              bundleBootstrap == null && behaviors.isEmpty() ? null : BundlePublication.INLINE_CSP;
          case OutputMode.External _ -> bundleBootstrap == null ? null : externalPolicy(resources);
        };
    return policy == null ? Map.of() : Map.of("Content-Security-Policy", policy);
  }

  private String externalPolicy(HtmlWriter.Resources resources) {
    var importMap = resources.importMap(behaviors);
    return importMap == null
        ? BundlePublication.CSP
        : BundlePublication.CSP.replace(
            "script-src 'self'", "script-src 'self' " + ScriptModules.cspHash(importMap));
  }

  /// An inspection snapshot of this page's element tree.
  PageTree tree() {
    return PageTree.of(headNodes, bodyNodes);
  }

  /// This page's own CSS under `theme`, without any shared site stylesheet.
  String stylesheet(Theme theme) {
    return styles.render(theme);
  }

  /// Copies this page's CSS into `target`, a site-level stylesheet collector.
  void contributeStylesTo(StyleSheet target) {
    target.mergeFrom(styles);
  }
}
