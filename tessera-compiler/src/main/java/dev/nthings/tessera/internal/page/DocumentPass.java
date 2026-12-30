package dev.nthings.tessera.internal.page;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.asset.OutputPath;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.OutlineHeading;
import dev.nthings.tessera.core.StateKey;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.diagnostic.Location;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.document.PageAddress;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.document.ScriptModule;
import dev.nthings.tessera.internal.css.StyleSheet;
import dev.nthings.tessera.internal.document.DocumentTree;
import dev.nthings.tessera.internal.engine.LinkedNode;
import dev.nthings.tessera.internal.engine.Placement;
import dev.nthings.tessera.internal.engine.ViewNode;
import dev.nthings.tessera.internal.page.SizeMeter.PageSizes;
import dev.nthings.tessera.internal.resource.BundlePublication;
import dev.nthings.tessera.internal.resource.BundlePublication.File;
import dev.nthings.tessera.page.CompilationException;
import dev.nthings.tessera.page.PageDocument;
import java.net.URI;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/// The document backend of the shared [ViewExpansion]: orders one page's expansion (body, late
/// elements, end sections, head), links it, and collects what its content contributes to the page:
/// outline headings, scripts, bundles, head content and end-of-body sections.
final class DocumentPass {
  private final PageDocument document;
  final @Nullable PageAddress address;
  final @Nullable URI canonicalUrl;
  final BundlePublication bundles;
  final @Nullable PageSizes sizes;
  final StyleSheet styles = new StyleSheet();
  final DocumentExpansion expansion = new DocumentExpansion(this, styles);

  private final ArrayDeque<Runnable> late = new ArrayDeque<>();
  private final List<Deferred> deferred = new ArrayList<>();
  private final ArrayDeque<Contribution<Placement<DocumentContext, String>>> heads =
      new ArrayDeque<>();
  private final ArrayDeque<Contribution<Function<DocumentContext, ? extends DocumentContent>>>
      endSections = new ArrayDeque<>();
  // ElementRef keeps identity equality, so targets are told apart by handle.
  private final Map<ElementRef, Contribution<OutlineHeading>> headings = new LinkedHashMap<>();
  private final Set<StateKey<?>> endSectionOwners = new HashSet<>();
  private final Map<String, Contribution<PageScript>> scripts = new LinkedHashMap<>();
  private final Map<String, ScriptModule> workers = new LinkedHashMap<>();
  private final Map<String, ScriptModule> modules = new HashMap<>();
  private final Map<OutputPath, Asset> bundleAssets = new LinkedHashMap<>();
  private @Nullable File bootstrap;

  DocumentPass(
      PageDocument document,
      @Nullable PageAddress address,
      @Nullable URI canonicalUrl,
      BundlePublication bundles,
      @Nullable PageSizes sizes) {
    this.document = document;
    this.address = address;
    this.canonicalUrl = canonicalUrl;
    this.bundles = bundles;
    this.sizes = sizes;
  }

  private record Deferred(int priority, ViewNode<String> node) {}

  /// Content placed at a page-level position, with the component context that placed it.
  private record Contribution<T>(T content, Location placedBy) {}

  /// `headings` are the collected headings whose targets are bound, with their DOM ids.
  record Layout(
      List<LinkedNode<String>> bodyNodes,
      List<LinkedNode<String>> headNodes,
      List<PageHeading> headings) {}

  Layout layout() {
    var social = document.seo().social();
    var root =
        social == null ? document.bodyRoot() : Documents.fragment(social, document.bodyRoot());
    var bodyNodes = new ArrayList<ViewNode<String>>();
    bodyNodes.add(expansion.expandDocument(Location.ROOT, DocumentTree.capture(root)));
    resolveLate();
    var headNodes = new ArrayList<ViewNode<String>>();
    // Sections and head content may register further sections and head content in either direction.
    while (!endSections.isEmpty() || !heads.isEmpty()) {
      for (Contribution<Function<DocumentContext, ? extends DocumentContent>> next;
          (next = endSections.poll()) != null; ) {
        var section = next;
        defer(() -> expandSection(section), Integer.MAX_VALUE);
      }
      for (Contribution<Placement<DocumentContext, String>> head; (head = heads.poll()) != null; ) {
        headNodes.add(expansion.expandDocument(head.placedBy(), head.content()));
        resolveLate();
      }
    }

    deferred.sort(Comparator.comparingInt(Deferred::priority));
    deferred.forEach(content -> bodyNodes.add(content.node()));
    return new Layout(link(bodyNodes), link(headNodes), resolveHeadings());
  }

  /// Links each document forest in one sibling namespace, including deferred body content and
  /// separately contributed head elements. Writers emit each group's children in its place.
  private List<LinkedNode<String>> link(List<ViewNode<String>> nodes) {
    return expansion.link(ViewNode.fragment(Location.ROOT, nodes));
  }

  /// Resolves each collected heading's target; an unbound target is reported.
  private List<PageHeading> resolveHeadings() {
    var resolved = new ArrayList<PageHeading>();
    for (var placed : headings.values()) {
      var heading = placed.content();
      var domId =
          expansion
              .state()
              .boundId(heading.target(), "Heading \"" + heading.title() + "\"", placed.placedBy());
      if (domId != null) {
        resolved.add(new PageHeading(domId, heading.title(), heading.level()));
      }
    }
    return resolved;
  }

  /// Expands an end-of-page section in its registering component context, then its late elements.
  private ViewNode<String> expandSection(
      Contribution<Function<DocumentContext, ? extends DocumentContent>> section) {
    var node = expansion.expandDocument(section.placedBy(), "Document end", section.content());
    resolveLate();
    return node;
  }

  private void resolveLate() {
    for (Runnable next; (next = late.poll()) != null; ) {
      next.run();
    }
  }

  RuntimeException failureContext(Diagnostic diagnostic) {
    return new CompilationException(List.of(PageCompiler.locate(diagnostic, document, address)));
  }

  ViewNode<String> defer(Supplier<ViewNode<String>> content, int priority) {
    // Expanded first, so deferred elements nested in it are queued before it.
    var node = content.get();
    deferred.add(new Deferred(priority, node));
    return new ViewNode.Empty<>();
  }

  ViewNode<String> late(Supplier<ViewNode<String>> content) {
    var slot = new ViewNode.Slot<String>();
    late.add(() -> slot.fill(content.get()));
    return slot;
  }

  void registerHeading(OutlineHeading heading, Location placedBy) {
    headings.putIfAbsent(heading.target(), new Contribution<>(heading, placedBy));
  }

  /// The headings expanded so far, at most one per target.
  List<OutlineHeading> headings() {
    return headings.values().stream().map(Contribution::content).toList();
  }

  void contributeHead(Placement<DocumentContext, String> content, Location placedBy) {
    heads.add(new Contribution<>(content, placedBy));
  }

  /// Keeps the first section per `owner`.
  void atDocumentEnd(
      StateKey<?> owner,
      Function<DocumentContext, ? extends DocumentContent> section,
      Location placedBy) {
    if (endSectionOwners.add(owner)) {
      endSections.add(new Contribution<>(section, placedBy));
    }
  }

  void contributeWorker(ScriptModule worker, Location placedBy) {
    var known = workers.putIfAbsent(worker.name(), worker);
    if (known != null && !known.equals(worker)) {
      expansion
          .state()
          .report(
              placedBy,
              "script-module-conflict",
              "Two dedicated workers on this page use the name " + worker.name(),
              "Share a single definition or give each worker its own name.");
    }
  }

  List<ScriptModule> workers() {
    return List.copyOf(workers.values());
  }

  void contributeScript(PageScript script, Location placedBy) {
    var first = scripts.putIfAbsent(script.id(), new Contribution<>(script, placedBy));
    if (first != null) {
      if (!first.content().equals(script)) {
        var origin = first.placedBy().describe();
        expansion
            .state()
            .report(
                placedBy,
                "page-script-conflict",
                "Page script \""
                    + script.id()
                    + "\" differs from its first registration at "
                    + (origin.isBlank() ? "the document root" : origin),
                "Use identical source, imports and timing for this ID, or choose a different ID.");
      }
      return;
    }
    for (var module : script.imports()) {
      var known = modules.putIfAbsent(module.name(), module);
      if (known != null && !known.equals(module)) {
        expansion
            .state()
            .report(
                placedBy,
                "script-module-conflict",
                "Page script \""
                    + script.id()
                    + "\" imports script module \""
                    + module.name()
                    + "\" with another source than an earlier import on the page",
                "Import one source under each module name, or give the other module its own name.");
      }
    }
  }

  /// Contributes the mount's bundle and bootstrap, and returns its host attributes.
  Map<String, String> contributeBundle(DocumentTree.Mount mount) {
    var entry = bundles.entry(mount.bundle());
    var shared = bundles.bootstrap();
    bootstrap = shared;
    bundleAssets.putIfAbsent(shared.asset().path(), shared.asset());
    bundleAssets.putIfAbsent(entry.launcher().path(), entry.launcher());
    bundleAssets.putIfAbsent(entry.image().path(), entry.image());
    if (sizes != null) {
      sizes.mount(shared.asset(), entry.launcher(), entry.image(), mount.activation());
    }
    return entry.attributes();
  }

  List<PageScript> scripts() {
    return scripts.values().stream().map(Contribution::content).toList();
  }

  List<Asset> bundleAssets() {
    return List.copyOf(bundleAssets.values());
  }

  @Nullable File bootstrap() {
    return bootstrap;
  }
}
