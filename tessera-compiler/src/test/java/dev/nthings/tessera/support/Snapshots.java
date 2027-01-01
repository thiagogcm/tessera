package dev.nthings.tessera.support;

import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.Declarations;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.diagnostic.Location;
import dev.nthings.tessera.diagnostic.SourceLocation;
import dev.nthings.tessera.internal.authoring.BackendContent;
import dev.nthings.tessera.internal.authoring.TagData;
import dev.nthings.tessera.internal.css.StyleSheet;
import dev.nthings.tessera.internal.diagnostic.SourceAttributes;
import dev.nthings.tessera.internal.engine.ExpansionContext;
import dev.nthings.tessera.internal.engine.LinkedNode;
import dev.nthings.tessera.internal.engine.Placement;
import dev.nthings.tessera.internal.engine.ViewExpansion;
import dev.nthings.tessera.internal.engine.ViewNode;
import dev.nthings.tessera.internal.engine.ViewScope;
import dev.nthings.tessera.page.CompilationException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/// Portable expansion for tests inspecting linked structure and scoped styles.
public final class Snapshots extends ViewExpansion<ViewContext, Void> {
  public record Snapshot(List<LinkedNode<Void>> roots, StyleSheet styles, Set<String> ids) {}

  private Snapshots(String scope, StyleSheet previous) {
    super(new StyleSheet(previous), ViewScope.host(scope));
  }

  /// Renders portable `content` in an isolated tree with page-level ids.
  public static Snapshot render(Content content) {
    return render(content, "");
  }

  public static Snapshot render(Content content, String scope) {
    return render(content, scope, new StyleSheet());
  }

  /// Renders `content` like a root turn after one that rendered `previous`.
  public static Snapshot render(Content content, String scope, StyleSheet previous) {
    var pass = new Snapshots(scope, previous);
    var nodes = pass.expandRoot(_ -> content);
    if (!pass.state.diagnostics().isEmpty()) {
      throw new CompilationException(pass.state.diagnostics());
    }
    return new Snapshot(nodes, pass.styles, pass.state.ids());
  }

  /// The text of each embedded style rule of `snapshot`, in order.
  public static List<String> styleRules(Snapshot snapshot) {
    return snapshot.styles().embeddedRules().stream().map(StyleSheet.Rule::css).toList();
  }

  @Override
  protected ViewContext context(ExpansionContext context) {
    return context;
  }

  @Override
  protected @Nullable SourceAttributes sources(
      Map<String, String> attributes, @Nullable SourceLocation source) {
    return null;
  }

  @Override
  protected ViewNode<Void> extension(
      Placement.Extension<ViewContext, Void> content, ExpansionContext context) {
    throw new AssertionError(content);
  }

  @Override
  protected ViewNode<Void> backend(BackendContent content, ExpansionContext context) {
    throw new AssertionError(content);
  }

  @Override
  protected @Nullable Void interact(
      TagData element, @Nullable Void payload, Location location, ExpansionContext context) {
    return null;
  }

  @Override
  protected void expanded(ViewNode.Tag<Void> node, TagData element, ExpansionContext context) {}

  @Override
  protected RuntimeException failureContext(Diagnostic diagnostic) {
    return new CompilationException(List.of(diagnostic));
  }

  @Override
  protected Map<String, String> liveDeclarations(Declarations live, Declarations into) {
    return styles.registerLive(live, into);
  }
}
