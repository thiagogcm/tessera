package dev.nthings.tessera.compiler;

import dev.nthings.tessera.compiler.DocumentState.Contribution;
import dev.nthings.tessera.core.Diagnostic;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.Location;
import dev.nthings.tessera.core.OutlineHeading;
import dev.nthings.tessera.core.ViewKey;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.document.PageAddress;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.internal.css.StyleSheet;
import dev.nthings.tessera.internal.document.DocumentNode;
import dev.nthings.tessera.internal.view.LinkedNode;
import dev.nthings.tessera.internal.view.ViewNode;
import java.net.URI;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.function.Function;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/// The document backend of the shared [ViewExpansion]: orders one page's expansion (body, late
/// elements, end sections, head), links it, flattens its groups, and checks the document-only
/// element contracts.
final class DocumentPass {
  private final String pageTitle;
  final @Nullable URI canonicalUrl;
  private final @Nullable PageAddress address;
  private final DocumentState contributions = new DocumentState();
  private final DocumentExpansion expansion;
  private final BundlePublication bundles;
  private final ArrayDeque<Runnable> pending = new ArrayDeque<>();
  private final PriorityQueue<Deferred> deferred = new PriorityQueue<>();
  private long sequence;

  private DocumentPass(
      PageDocument document,
      @Nullable PageAddress address,
      @Nullable URI canonicalUrl,
      StyleSheet styles,
      BundlePublication bundles) {
    this.pageTitle = document.title();
    this.canonicalUrl = canonicalUrl;
    this.address = address;
    this.bundles = bundles;
    this.expansion = new DocumentExpansion(this, styles);
  }

  private record Deferred(int priority, long sequence, ViewNode<String> node)
      implements Comparable<Deferred> {
    @Override
    public int compareTo(Deferred other) {
      var order = Integer.compare(priority, other.priority);
      return order != 0 ? order : Long.compare(sequence, other.sequence);
    }
  }

  /// `headings` are the collected headings whose targets are bound, with their DOM ids.
  record Result(
      List<LinkedNode<String>> bodyNodes,
      List<LinkedNode<String>> headNodes,
      List<PageHeading> headings,
      DocumentState contributions,
      CompilationState compilation) {}

  static Result layout(
      PageDocument document,
      @Nullable PageAddress address,
      @Nullable URI canonicalUrl,
      StyleSheet styles,
      BundlePublication bundles) {
    return new DocumentPass(document, address, canonicalUrl, styles, bundles).document(document);
  }

  /// Where the page is published, or null for a standalone page.
  @Nullable PageAddress address() {
    return address;
  }

  private Result document(PageDocument document) {
    var social = document.seo().social();
    var root =
        social == null ? document.bodyRoot() : Documents.fragment(social, document.bodyRoot());
    var body = expansion.expandDocument(Location.ROOT, DocumentNode.capture(root));
    resolveLate();
    // Sections and head content may register further sections and head content in either
    // direction, so both lists are read by index until neither grows.
    var sections = contributions.documentEndSections();
    var headElements = contributions.headElements();
    var heads = new ArrayList<ViewNode<String>>();
    var sectionCount = 0;
    var headCount = 0;
    while (sectionCount < sections.size() || headCount < headElements.size()) {
      for (; sectionCount < sections.size(); sectionCount++) {
        var section = sections.get(sectionCount);
        defer(() -> expandSection(section), Integer.MAX_VALUE);
      }
      for (; headCount < headElements.size(); headCount++) {
        var head = headElements.get(headCount);
        heads.add(expansion.expandDocument(head.placedBy(), head.content()));
        resolveLate();
      }
    }

    var bodies = new ArrayList<ViewNode<String>>();
    bodies.add(body);
    for (Deferred next; (next = deferred.poll()) != null; ) {
      bodies.add(next.node());
    }
    var bodyNodes = link(bodies);
    var headNodes = link(heads);
    var headings = resolveHeadings();
    var state = new CompilationState(pageTitle, expansion.state());
    return new Result(bodyNodes, headNodes, headings, contributions, state);
  }

  /// Links each document forest in one sibling namespace, including deferred body content and
  /// separately contributed head elements. Writers emit each group's children in its place.
  private List<LinkedNode<String>> link(List<ViewNode<String>> nodes) {
    return expansion.link(ViewNode.fragment(Location.ROOT, nodes));
  }

  /// Resolves each collected heading's target; an unbound target is reported.
  private List<PageHeading> resolveHeadings() {
    var headings = new ArrayList<PageHeading>();
    for (var placed : contributions.headings()) {
      var heading = placed.content();
      var domId =
          expansion
              .state()
              .boundId(heading.target(), "Heading \"" + heading.title() + "\"", placed.placedBy());
      if (domId != null) {
        headings.add(new PageHeading(domId, heading.title(), heading.level()));
      }
    }
    return headings;
  }

  /// Expands an end-of-page section in its registering component context, then its late elements.
  private ViewNode<String> expandSection(
      Contribution<Function<DocumentContext, ? extends DocumentContent>> section) {
    var node = expansion.expandDocument(section.placedBy(), "Document end", section.content());
    resolveLate();
    return node;
  }

  private void resolveLate() {
    for (Runnable next; (next = pending.poll()) != null; ) {
      next.run();
    }
  }

  RuntimeException failureContext(Diagnostic diagnostic) {
    return new CompilationException(List.of(CompilationState.atPage(diagnostic, pageTitle)));
  }

  ViewNode<String> defer(Supplier<ViewNode<String>> content, int priority) {
    // Expanded first, so deferred elements nested in it are queued before it.
    var node = content.get();
    deferred.add(new Deferred(priority, sequence++, node));
    return new ViewNode.Empty<>();
  }

  ViewNode<String> late(Supplier<ViewNode<String>> content) {
    var slot = new ViewNode.Slot<String>();
    pending.add(() -> slot.fill(content.get()));
    return slot;
  }

  void registerHeading(OutlineHeading heading, Location placedBy) {
    contributions.registerHeading(heading, placedBy);
  }

  /// The headings expanded so far, at most one per target.
  List<OutlineHeading> headings() {
    return contributions.headings().stream().map(Contribution::content).toList();
  }

  void contributeHead(DocumentNode content, Location placedBy) {
    contributions.contributeHead(content, placedBy);
  }

  void atDocumentEnd(
      ViewKey<?> owner,
      Function<DocumentContext, ? extends DocumentContent> section,
      Location placedBy) {
    contributions.atDocumentEnd(owner, section, placedBy);
  }

  Map<String, String> mountAttributes(DocumentNode.Mount mount) {
    var entry = bundles.entry(mount.bundle());
    contributions.contributeBundle(bundles.bootstrap(), entry);
    var attributes = new LinkedHashMap<String, String>();
    attributes.put(BundlePublication.MOUNT_ATTRIBUTE, "");
    attributes.put("data-tessera-entry", entry.launcher().asset().path().value());
    attributes.put("data-tessera-integrity", entry.launcher().integrity());
    attributes.put("data-tessera-image", entry.image());
    attributes.put("data-tessera-resources", entry.resources());
    attributes.put("data-tessera-view", mount.view());
    return attributes;
  }

  void contributeScript(PageScript script, Location placedBy) {
    contributions.contributeScript(script, placedBy);
  }
}
