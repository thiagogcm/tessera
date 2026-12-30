package dev.nthings.tessera.internal.live;

import dev.nthings.tessera.core.TagName;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.Declarations;
import dev.nthings.tessera.css.Theme;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.diagnostic.Location;
import dev.nthings.tessera.diagnostic.SourceLocation;
import dev.nthings.tessera.internal.css.StyleSheet;
import dev.nthings.tessera.internal.diagnostic.SourceAttributes;
import dev.nthings.tessera.internal.diagnostic.WebImageCapture;
import dev.nthings.tessera.internal.engine.DiagnosticSink;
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
  /// one page keep distinct ids. `themeCheck` returns the contrast failures of a theme that an
  /// element or scope sets. Authoring errors are reported together in a [ViewException].
  public static <C extends ViewContext, M> ViewSnapshot<M> render(
      Function<C, Placement<C, M>> content,
      String scope,
      StyleSheet previous,
      Function<ViewContext, C> liveContext,
      HostValidator<M> validator,
      Function<Theme, List<Diagnostic>> themeCheck) {
    var styles = new StyleSheet(previous);
    var expansion = new LiveExpansion<>(styles, scope, liveContext, validator, themeCheck);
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
    private final Function<ViewContext, C> liveContext;
    private final HostValidator<M> validator;

    LiveExpansion(
        StyleSheet styles,
        String scope,
        Function<ViewContext, C> liveContext,
        HostValidator<M> validator,
        Function<Theme, List<Diagnostic>> themeCheck) {
      super(styles, ViewScope.host(scope), themeCheck);
      this.liveContext = liveContext;
      this.validator = validator;
    }

    ViewNode<M> expandRoot(Function<C, Placement<C, M>> content) {
      return expandWith("Expand", content, root);
    }

    @Override
    protected @Nullable SourceAttributes sources(
        Map<String, String> attributes, @Nullable SourceLocation source) {
      return WebImageCapture.enabled() ? new SourceAttributes(attributes, source) : null;
    }

    @Override
    protected C context(ExpansionContext context) {
      return liveContext.apply(context);
    }

    @Override
    protected ViewNode<M> extension(Placement.Extension<C, M> content, ExpansionContext context) {
      return new LinkedNode.Special<>(((EffectPlacement<C, M>) content).payload(), false);
    }

    @Override
    protected void checkHost(ViewNode.Tag<M> host) {
      var payload = host.payload();
      if (payload != null) {
        validator.validate(payload, host.tag(), host.attributes(), host.location(), state);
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
