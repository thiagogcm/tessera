package dev.nthings.tessera.internal.live;

import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.TagName;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.Declarations;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.diagnostic.Location;
import dev.nthings.tessera.diagnostic.SourceLocation;
import dev.nthings.tessera.internal.authoring.BackendContent;
import dev.nthings.tessera.internal.authoring.Interaction;
import dev.nthings.tessera.internal.authoring.TagData;
import dev.nthings.tessera.internal.css.StyleSheet;
import dev.nthings.tessera.internal.diagnostic.DiagnosticSink;
import dev.nthings.tessera.internal.diagnostic.SourceAttributes;
import dev.nthings.tessera.internal.diagnostic.WebImageCapture;
import dev.nthings.tessera.internal.engine.ExpansionContext;
import dev.nthings.tessera.internal.engine.LinkedNode;
import dev.nthings.tessera.internal.engine.Placement;
import dev.nthings.tessera.internal.engine.ViewExpansion;
import dev.nthings.tessera.internal.engine.ViewNode;
import dev.nthings.tessera.internal.engine.ViewScope;
import dev.nthings.tessera.internal.engine.ViewValidation;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/// Renders one turn of a live root. The caller owns the type of its bindings and effect payloads.
public final class ViewRenderer {

  private ViewRenderer() {}

  /// What the owner of a root adds to the shared expansion.
  public interface Backend<C extends ViewContext, M> {
    /// The context that live callbacks receive.
    C context(ViewContext base);

    /// The live placement in `content`, or null when it belongs to a document.
    @Nullable Placement<C, M> placement(BackendContent content);

    /// The payload of an element that carries `interaction` and, from its own placement, `payload`.
    M interact(Interaction interaction, @Nullable M payload, C context);

    void validate(
        M payload,
        TagName tag,
        Map<String, String> attributes,
        Location location,
        DiagnosticSink reporter);
  }

  /// Renders into a linked snapshot with embedded CSS. `previous` is the [ViewSnapshot#styles()] of
  /// the root's previous render, or an empty stylesheet, so rules that render already serialized
  /// are not serialized again. Generated and scoped DOM ids are prefixed with `scope`, so roots on
  /// one page keep distinct ids. Authoring errors are reported together in a [ViewException].
  public static <C extends ViewContext, M> ViewSnapshot<M> render(
      Function<C, ? extends Content> content,
      String scope,
      StyleSheet previous,
      Backend<C, M> backend) {
    var styles = new StyleSheet(previous);
    var expansion = new LiveExpansion<>(styles, scope, backend);
    var nodes = expansion.link(expansion.expandRoot(content));
    var state = expansion.state();
    ViewValidation.check(nodes, state);
    var diagnostics = state.diagnostics();
    if (!diagnostics.isEmpty()) {
      throw new ViewException(diagnostics);
    }
    return new ViewSnapshot<>(nodes, styles, state.references(), state.ids());
  }

  private static final class LiveExpansion<C extends ViewContext, M> extends ViewExpansion<C, M> {
    private final Backend<C, M> backend;

    LiveExpansion(StyleSheet styles, String scope, Backend<C, M> backend) {
      super(styles, ViewScope.host(scope));
      this.backend = backend;
    }

    ViewNode<M> expandRoot(Function<C, ? extends Content> content) {
      return expandWith("Expand", content, root);
    }

    @Override
    protected @Nullable SourceAttributes sources(
        Map<String, String> attributes, @Nullable SourceLocation source) {
      return WebImageCapture.enabled() ? new SourceAttributes(attributes, source) : null;
    }

    @Override
    protected C context(ExpansionContext context) {
      return backend.context(context);
    }

    @Override
    protected ViewNode<M> backend(BackendContent content, ExpansionContext context) {
      var placement = backend.placement(content);
      if (placement != null) {
        return lower(placement, context);
      }
      state.report(
          context.location(),
          "document-only-content",
          content.describe() + " works only in a static page",
          "Place it in the page around the browser root, or build it from portable elements.");
      return new ViewNode.Empty<>();
    }

    @Override
    protected M interact(
        Interaction interaction, @Nullable M payload, Location location, ExpansionContext context) {
      return backend.interact(interaction, payload, context(context));
    }

    @Override
    protected ViewNode<M> extension(Placement.Extension<C, M> content, ExpansionContext context) {
      return new LinkedNode.Special<>(((EffectPlacement<C, M>) content).payload(), false);
    }

    @Override
    protected void expanded(ViewNode.Tag<M> node, TagData element, ExpansionContext context) {
      var payload = node.payload();
      if (payload != null) {
        backend.validate(payload, node.tag(), node.attributes(), node.location(), state);
      }
    }

    @Override
    protected RuntimeException failureContext(Diagnostic diagnostic) {
      return new ViewException(List.of(diagnostic));
    }

    @Override
    protected Map<String, String> liveDeclarations(Declarations live, Declarations into) {
      return styles.registerLive(live, into);
    }
  }
}
