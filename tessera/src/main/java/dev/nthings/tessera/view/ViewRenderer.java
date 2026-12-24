package dev.nthings.tessera.view;

import dev.nthings.tessera.core.Diagnostic;
import dev.nthings.tessera.core.Location;
import dev.nthings.tessera.core.TagName;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.Declarations;
import dev.nthings.tessera.internal.css.StyleSheet;
import dev.nthings.tessera.internal.view.DiagnosticSink;
import dev.nthings.tessera.internal.view.ExpansionContext;
import dev.nthings.tessera.internal.view.LinkedNode;
import dev.nthings.tessera.internal.view.ViewExpansion;
import dev.nthings.tessera.internal.view.ViewNode;
import dev.nthings.tessera.internal.view.ViewScope;
import dev.nthings.tessera.internal.view.ViewValidation;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/// Renders one turn of a live root. The caller owns the type of its bindings and effect payloads.
public final class ViewRenderer {

  private ViewRenderer() {}

  @FunctionalInterface
  public interface HostValidator<M> {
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
  public static <M> ViewSnapshot<M> render(
      Function<ViewContext, LiveNode<M>> content,
      String scope,
      StyleSheet previous,
      UnaryOperator<ViewContext> liveContext,
      HostValidator<M> validator) {
    var styles = new StyleSheet(previous);
    var expansion = new LiveExpansion<>(styles, scope, liveContext, validator);
    var nodes = expansion.link(expansion.expandRoot(content));
    var state = expansion.state();
    ViewValidation.check(nodes, state);
    var diagnostics = state.diagnostics();
    if (!diagnostics.isEmpty()) {
      throw new ViewException(diagnostics);
    }
    return new ViewSnapshot<>(nodes, styles, state.references(), state.ids());
  }

  private static final class LiveExpansion<M> extends ViewExpansion<M> {
    private final UnaryOperator<ViewContext> liveContext;
    private final HostValidator<M> validator;

    LiveExpansion(
        StyleSheet styles,
        String scope,
        UnaryOperator<ViewContext> liveContext,
        HostValidator<M> validator) {
      super(styles, ViewScope.host(scope));
      this.liveContext = liveContext;
      this.validator = validator;
    }

    ViewNode<M> expandRoot(Function<ViewContext, LiveNode<M>> content) {
      return expandLive(
          callback(root, "Expand", () -> content.apply(liveContext.apply(root))), root);
    }

    private ViewNode<M> expandLive(LiveNode<M> content, ExpansionContext context) {
      return switch (content) {
        case LiveNode.Portable<M>(var element) -> expandPortable(element, context);
        case LiveNode.Host<M> host -> liveHost(host, context);
        case LiveNode.Composed<M>(var composition) ->
            compose(composition, context, this::expandLive);
        case LiveNode.Fragment<M>(var children) ->
            ViewNode.fragment(context.location(), children(children, context, this::expandLive));
        case LiveNode.Keyed<M>(var key, var child) ->
            keyed(key, context, inner -> expandLive(child, inner));
        case LiveNode.ComponentPlacement<M>(var type, var source, var expand) ->
            component(
                type,
                source,
                context,
                child ->
                    expandLive(
                        callback(child, "Expand", () -> expand.apply(liveContext.apply(child))),
                        child));
        case LiveNode.ScopePlacement<M>(var scope, var source, var expand) ->
            scope(
                scope,
                source,
                context,
                child ->
                    liveHost(
                        callback(child, "Expand", () -> expand.apply(liveContext.apply(child))),
                        child));
        case LiveNode.EffectPlacement<M>(var payload) -> new LinkedNode.Special<>(payload, false);
      };
    }

    private ViewNode.Tag<M> liveHost(LiveNode.Host<M> host, ExpansionContext context) {
      var payload = host.payload();
      var tag =
          tag(
              host.host(),
              child -> children(host.children(), child, this::expandLive),
              payload,
              context);
      validator.validate(payload, tag.tag(), tag.attributes(), tag.location(), state);
      return tag;
    }

    @Override
    protected RuntimeException failureContext(Diagnostic diagnostic) {
      return new ViewException(List.of(diagnostic));
    }

    @Override
    protected Map<String, String> liveDeclarations(Declarations live, Declarations into) {
      var values = new LinkedHashMap<String, String>();
      styles.registerLive(live, values, into);
      return values;
    }
  }
}
