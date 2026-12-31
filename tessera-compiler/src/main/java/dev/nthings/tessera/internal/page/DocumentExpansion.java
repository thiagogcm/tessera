package dev.nthings.tessera.internal.page;

import dev.nthings.tessera.components.ThemeContrast;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.TagName;
import dev.nthings.tessera.css.Declarations;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.diagnostic.Location;
import dev.nthings.tessera.diagnostic.SourceLocation;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.document.WasmActivation;
import dev.nthings.tessera.internal.authoring.AuthoringAccess;
import dev.nthings.tessera.internal.authoring.BundledBehavior;
import dev.nthings.tessera.internal.css.StyleSheet;
import dev.nthings.tessera.internal.diagnostic.SourceAttributes;
import dev.nthings.tessera.internal.document.DocumentTree;
import dev.nthings.tessera.internal.document.MountAttributes;
import dev.nthings.tessera.internal.engine.ExpansionContext;
import dev.nthings.tessera.internal.engine.LinkedNode;
import dev.nthings.tessera.internal.engine.Placement;
import dev.nthings.tessera.internal.engine.ViewExpansion;
import dev.nthings.tessera.internal.engine.ViewNode;
import dev.nthings.tessera.internal.engine.ViewScope;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/// Lowers document placements into shared expansion. The static compiler controls when document
/// contributions are evaluated; the only backend-specific leaf payload is trusted HTML.
final class DocumentExpansion extends ViewExpansion<DocumentContext, String> {

  private static final Map<BundledBehavior, PageScript> BUNDLED_SCRIPTS = new ConcurrentHashMap<>();

  private final DocumentPass assembly;

  DocumentExpansion(DocumentPass assembly, StyleSheet styles) {
    super(styles, ViewScope.ROOT, ThemeContrast::check);
    this.assembly = assembly;
  }

  ViewNode<String> expandDocument(Location placedBy, Placement<DocumentContext, String> content) {
    return expand(content, root.withPlacement(placedBy));
  }

  ViewNode<String> expandDocument(
      Location placedBy,
      String phase,
      Function<DocumentContext, ? extends DocumentContent> content) {
    return expand(phase, content, root.withPlacement(placedBy));
  }

  private ViewNode<String> expand(
      String phase,
      Function<DocumentContext, ? extends DocumentContent> content,
      ExpansionContext context) {
    return expandWith(phase, document -> DocumentTree.capture(content.apply(document)), context);
  }

  @Override
  protected @Nullable SourceAttributes sources(
      Map<String, String> attributes, @Nullable SourceLocation source) {
    return assembly.bundles.sources() ? new SourceAttributes(attributes, source) : null;
  }

  @Override
  protected DocumentContext context(ExpansionContext context) {
    return new PageContext(context, assembly);
  }

  @Override
  protected ViewNode<String> extension(
      Placement.Extension<DocumentContext, String> content, ExpansionContext context) {
    return switch ((DocumentTree.Special) content) {
      case DocumentTree.Raw(var html) -> new LinkedNode.Special<>(html, !html.isBlank());
      case DocumentTree.Script(var type, var source) ->
          new LinkedNode.Special<>(HtmlWriter.script(type, source, assembly.sizes), true);
      case DocumentTree.Deferred deferred ->
          assembly.defer(
              () ->
                  expand(
                      deferred.child(),
                      context.withNamespace(TagName.Namespace.HTML).withFrame(null)),
              deferred.priority());
      case DocumentTree.Late(var late) -> assembly.late(() -> expand("Late", late, context));
      case DocumentTree.Mount mount -> {
        var host = Elements.div().id(ElementRef.page(mount.id()));
        assembly.contributeBundle(mount).forEach(host::attr);
        host.attr(MountAttributes.VIEW, mount.view());
        styles.registerPercentage("--tessera-progress");
        if (mount.activation() != WasmActivation.LOAD) {
          host.attr(MountAttributes.ACTIVATION, mount.activation().name().toLowerCase(Locale.ROOT));
        }
        // The fallback takes the ids the live root will render, so its first commit can hand
        // focus and the reading position over by id.
        var fallbackScope = ViewScope.host(mount.id());
        yield tag(
            host,
            child -> List.of(expand(mount.fallback(), child.withRootScope(fallbackScope))),
            null,
            context);
      }
    };
  }

  @Override
  protected RuntimeException failureContext(Diagnostic diagnostic) {
    return assembly.failureContext(diagnostic);
  }

  @Override
  protected Map<String, String> liveDeclarations(Declarations live, Declarations into) {
    into.mergeFrom(live);
    return Map.of();
  }

  @Override
  protected ViewNode.Tag<String> tag(
      TagElement host,
      Function<ExpansionContext, List<ViewNode<String>>> extra,
      @Nullable String payload,
      ExpansionContext context) {
    var node = super.tag(host, extra, payload, context);
    var element = AuthoringAccess.get().tag(host);
    var heading = element.navigationHeading;
    if (heading != null) {
      assembly.registerHeading(heading, node.location());
    }
    var behavior = element.behavior;
    if (behavior != null) {
      assembly.contributeScript(bundledScript(behavior), context.location());
    }
    if (node.companion() != null) {
      assembly.contributeScript(bundledScript(BundledBehavior.TOOLTIP), context.location());
    }
    return node;
  }

  /// The script of `behavior`, bundled beside this class under its name.
  private static PageScript bundledScript(BundledBehavior behavior) {
    return BUNDLED_SCRIPTS.computeIfAbsent(
        behavior,
        bundled -> {
          var name = bundled.script();
          var script = PageScript.fromResource(name, DocumentExpansion.class, name + ".js");
          return bundled.blocksRendering() ? script.withBlockingRender() : script;
        });
  }
}
