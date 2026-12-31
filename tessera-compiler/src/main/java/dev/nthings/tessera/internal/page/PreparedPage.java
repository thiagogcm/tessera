package dev.nthings.tessera.internal.page;

import dev.nthings.tessera.css.TransitionKey;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.diagnostic.Location;
import dev.nthings.tessera.document.PageAddress;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.document.ScriptModule;
import dev.nthings.tessera.internal.css.StyleSheet;
import dev.nthings.tessera.internal.document.DocumentPayload;
import dev.nthings.tessera.internal.engine.LinkedNode;
import dev.nthings.tessera.internal.resource.BundlePublication;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.page.PublishedBundle;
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
/// - `registeredDomIds`: DOM ids and named anchors on this page, for checking fragment links across
///   pages
/// - `outgoingLinks` and `transitionLocations`: the first authoring location of each outgoing URL
///   and transition key; [#locate(Location)] adds the page to one of them
/// - `headings`: navigation headings, in registration order
/// - `scripts`: page scripts, in contribution order
/// - `workers`: dedicated module entries declared on this page
/// - `mounts`: the page's Wasm mounts, with the files that their bundles publish
public record PreparedPage(
    PageDocument document,
    @Nullable PageAddress address,
    @Nullable URI canonicalUrl,
    String schemeOrder,
    StyleSheet styles,
    List<LinkedNode<DocumentPayload>> bodyNodes,
    List<LinkedNode<DocumentPayload>> headNodes,
    Set<String> registeredDomIds,
    Map<String, Location> outgoingLinks,
    Map<TransitionKey, Location> transitionLocations,
    List<PageHeading> headings,
    List<PageScript> scripts,
    List<ScriptModule> workers,
    BundlePublication.Mounts mounts,
    List<Diagnostic> warnings) {

  /// The published bundles of this page and when each one starts.
  public List<PublishedBundle> bundles() {
    return mounts.manifest(file());
  }

  /// The output path of this page, or null for a standalone page.
  public @Nullable String file() {
    return address == null ? null : address.outputPath().value();
  }

  /// `location` of this page's expansion, with the page's route and title.
  public Location locate(Location location) {
    return PageCompiler.locate(location, document, address);
  }
}
