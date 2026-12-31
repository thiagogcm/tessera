package dev.nthings.tessera.internal.page;

import dev.nthings.tessera.components.ThemeContrast;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.OutlineHeading;
import dev.nthings.tessera.core.StateKey;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.TagName;
import dev.nthings.tessera.css.ColorScheme;
import dev.nthings.tessera.css.Declarations;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.diagnostic.Location;
import dev.nthings.tessera.diagnostic.SourceLocation;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.document.PageAddress;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.document.ScriptModule;
import dev.nthings.tessera.document.WasmActivation;
import dev.nthings.tessera.internal.authoring.AuthoringAccess;
import dev.nthings.tessera.internal.authoring.BundledBehavior;
import dev.nthings.tessera.internal.css.StyleSheet;
import dev.nthings.tessera.internal.diagnostic.SourceAttributes;
import dev.nthings.tessera.internal.document.DocumentPayload;
import dev.nthings.tessera.internal.document.DocumentTree;
import dev.nthings.tessera.internal.document.MountAttributes;
import dev.nthings.tessera.internal.engine.ExpansionContext;
import dev.nthings.tessera.internal.engine.LinkedNode;
import dev.nthings.tessera.internal.engine.Placement;
import dev.nthings.tessera.internal.engine.ViewExpansion;
import dev.nthings.tessera.internal.engine.ViewNode;
import dev.nthings.tessera.internal.engine.ViewScope;
import dev.nthings.tessera.internal.foundation.Identifiers;
import dev.nthings.tessera.internal.resource.BundlePublication;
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
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/// The document backend of the shared [ViewExpansion]: orders one page's expansion (body, late
/// elements, end sections, head), lowers the placements only documents have, and collects what the
/// content contributes to the page: outline headings, scripts, bundles, head content and
/// end-of-body sections.
final class DocumentPass extends ViewExpansion<DocumentContext, DocumentPayload> {
  private static final Map<BundledBehavior, PageScript> BUNDLED_SCRIPTS = new ConcurrentHashMap<>();

  private final PageDocument document;
  final @Nullable PageAddress address;
  final @Nullable URI canonicalUrl;
  private final CompilationSettings settings;
  final BundlePublication.Mounts mounts;

  private final ArrayDeque<Runnable> late = new ArrayDeque<>();
  private final List<Deferred> deferred = new ArrayList<>();
  private final ArrayDeque<Contribution<Placement<DocumentContext, DocumentPayload>>> heads =
      new ArrayDeque<>();
  private final ArrayDeque<Contribution<Function<DocumentContext, ? extends DocumentContent>>>
      endSections = new ArrayDeque<>();
  // ElementRef keeps identity equality, so targets are told apart by handle.
  private final Map<ElementRef, Contribution<OutlineHeading>> headings = new LinkedHashMap<>();
  private final Set<StateKey<?>> endSectionOwners = new HashSet<>();
  private final Map<String, Contribution<PageScript>> scripts = new LinkedHashMap<>();
  private final Map<String, ScriptModule> workers = new LinkedHashMap<>();
  private final Map<String, ScriptModule> modules = new HashMap<>();

  DocumentPass(
      PageDocument document,
      @Nullable PageAddress address,
      @Nullable URI canonicalUrl,
      CompilationSettings settings,
      BundlePublication bundles) {
    super(new StyleSheet(), ViewScope.ROOT, ThemeContrast::check);
    this.document = document;
    this.address = address;
    this.canonicalUrl = canonicalUrl;
    this.settings = settings;
    mounts = bundles.new Mounts(address == null ? null : address.outputPath().value());
  }

  private record Deferred(int priority, ViewNode<DocumentPayload> node) {}

  /// Content placed at a page-level position, with the component context that placed it.
  private record Contribution<T>(T content, Location placedBy) {}

  /// `headings` are the collected headings whose targets are bound, with their DOM ids.
  record Layout(
      List<LinkedNode<DocumentPayload>> bodyNodes,
      List<LinkedNode<DocumentPayload>> headNodes,
      List<PageHeading> headings) {}

  Layout layout() {
    var social = document.seo().social();
    var body =
        social == null ? document.bodyRoot() : Documents.fragment(social, document.bodyRoot());
    var bodyNodes = new ArrayList<ViewNode<DocumentPayload>>();
    bodyNodes.add(expand(DocumentTree.capture(body), root));
    resolveLate();
    var headNodes = new ArrayList<ViewNode<DocumentPayload>>();
    // Sections and head content may register further sections and head content in either direction.
    while (!endSections.isEmpty() || !heads.isEmpty()) {
      while (!endSections.isEmpty()) {
        defer(expandSection(endSections.remove()), Integer.MAX_VALUE);
      }
      while (!heads.isEmpty()) {
        var head = heads.remove();
        headNodes.add(expand(head.content(), root.withPlacement(head.placedBy())));
        resolveLate();
      }
    }

    deferred.sort(Comparator.comparingInt(Deferred::priority));
    deferred.forEach(content -> bodyNodes.add(content.node()));
    // Each forest is one sibling namespace, with its deferred or separately contributed content.
    return new Layout(
        link(ViewNode.fragment(Location.ROOT, bodyNodes)),
        link(ViewNode.fragment(Location.ROOT, headNodes)),
        resolveHeadings());
  }

  /// Resolves each collected heading's target; an unbound target is reported.
  private List<PageHeading> resolveHeadings() {
    var resolved = new ArrayList<PageHeading>();
    for (var placed : headings.values()) {
      var heading = placed.content();
      var domId =
          state.boundId(heading.target(), "Heading \"" + heading.title() + "\"", placed.placedBy());
      if (domId != null) {
        resolved.add(new PageHeading(domId, heading.title(), heading.level()));
      }
    }
    return resolved;
  }

  /// Expands an end-of-page section in its registering component context, then its late elements.
  private ViewNode<DocumentPayload> expandSection(
      Contribution<Function<DocumentContext, ? extends DocumentContent>> section) {
    var node = expand("Document end", section.content(), root.withPlacement(section.placedBy()));
    resolveLate();
    return node;
  }

  private void resolveLate() {
    while (!late.isEmpty()) {
      late.remove().run();
    }
  }

  private ViewNode<DocumentPayload> expand(
      String phase,
      Function<DocumentContext, ? extends DocumentContent> content,
      ExpansionContext context) {
    return expandWith(phase, document -> DocumentTree.capture(content.apply(document)), context);
  }

  @Override
  protected @Nullable SourceAttributes sources(
      Map<String, String> attributes, @Nullable SourceLocation source) {
    return settings.sources() ? new SourceAttributes(attributes, source) : null;
  }

  @Override
  protected DocumentContext context(ExpansionContext context) {
    return new PageContext(context, this);
  }

  @Override
  protected ViewNode<DocumentPayload> extension(
      Placement.Extension<DocumentContext, DocumentPayload> content, ExpansionContext context) {
    return switch ((DocumentTree.Special) content) {
      case DocumentTree.Leaf(var payload, var readable) ->
          new LinkedNode.Special<>(payload, readable);
      case DocumentTree.Deferred(var child, var priority) ->
          // Expanded first, so deferred elements nested in it are queued before it.
          defer(
              expand(child, context.withNamespace(TagName.Namespace.HTML).withFrame(null)),
              priority);
      case DocumentTree.Late(var section) -> {
        var slot = new ViewNode.Slot<DocumentPayload>();
        late.add(() -> slot.fill(expand("Late", section, context)));
        yield slot;
      }
      case DocumentTree.Mount mount -> {
        var host = Elements.div().id(ElementRef.page(mount.id()));
        mounts.mount(mount.bundle(), mount.activation()).forEach(host::attr);
        host.attr(MountAttributes.VIEW, mount.view());
        styles.registerPercentage("--tessera-progress");
        if (mount.activation() != WasmActivation.LOAD) {
          host.attr(
              MountAttributes.ACTIVATION, Identifiers.fromConstant(mount.activation().name()));
        }
        // The fallback takes the ids the live root will render, so its first commit can hand
        // focus and the reading position over by id.
        var fallbackScope = ViewScope.host(mount.id());
        yield tag(
            host,
            child -> List.of(expand(mount.fallback(), child.withRootScope(fallbackScope))),
            new DocumentPayload.MountHost(mount.activation()),
            context);
      }
    };
  }

  private ViewNode<DocumentPayload> defer(ViewNode<DocumentPayload> node, int priority) {
    deferred.add(new Deferred(priority, node));
    return new ViewNode.Empty<>();
  }

  @Override
  protected RuntimeException failureContext(Diagnostic diagnostic) {
    return new CompilationException(List.of(PageCompiler.locate(diagnostic, document, address)));
  }

  @Override
  protected Map<String, String> liveDeclarations(Declarations live, Declarations into) {
    into.mergeFrom(live);
    return Map.of();
  }

  @Override
  protected ViewNode.Tag<DocumentPayload> tag(
      TagElement host,
      Function<ExpansionContext, List<ViewNode<DocumentPayload>>> extra,
      @Nullable DocumentPayload payload,
      ExpansionContext context) {
    var node = super.tag(host, extra, payload, context);
    var element = AuthoringAccess.get().tag(host);
    var heading = element.navigationHeading;
    if (heading != null) {
      headings.putIfAbsent(heading.target(), new Contribution<>(heading, node.location()));
    }
    var behavior = element.behavior;
    if (behavior != null) {
      contributeScript(bundledScript(behavior), context.location());
      if (behavior == BundledBehavior.COLOR_SCHEME) {
        checkSchemeChoice(node.location());
      }
    }
    if (node.companion() != null) {
      contributeScript(bundledScript(BundledBehavior.TOOLTIP), context.location());
    }
    return node;
  }

  /// The script of `behavior`, bundled beside this class under its name.
  private static PageScript bundledScript(BundledBehavior behavior) {
    return BUNDLED_SCRIPTS.computeIfAbsent(
        behavior,
        bundled -> {
          var name = bundled.script();
          var script = PageScript.fromResource(name, DocumentPass.class, name + ".js");
          return bundled.blocksRendering() ? script.withBlockingRender() : script;
        });
  }

  /// Reports a color scheme picker at `picker` when the theme leaves nothing to pick.
  private void checkSchemeChoice(Location picker) {
    var scheme = settings.theme().colorScheme();
    if (scheme != ColorScheme.LIGHT_DARK) {
      state.report(
          picker,
          "color-scheme-toggle-locked",
          "ColorSchemeToggle or ColorSchemeSelect has no effect with a theme locked to "
              + scheme.toCss(),
          "Use ColorScheme.LIGHT_DARK on the theme, or remove the color scheme control.");
    }
  }

  StyleSheet styles() {
    return styles;
  }

  /// The headings expanded so far, at most one per target.
  List<OutlineHeading> headings() {
    return headings.values().stream().map(Contribution::content).toList();
  }

  void contributeHead(Placement<DocumentContext, DocumentPayload> content, Location placedBy) {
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
      state.report(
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
        state.report(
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
        state.report(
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

  List<PageScript> scripts() {
    return scripts.values().stream().map(Contribution::content).toList();
  }
}
