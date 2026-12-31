package dev.nthings.tessera.internal.engine;

import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.ScopeDefinition;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.diagnostic.SourceLocation;
import dev.nthings.tessera.internal.authoring.ClassNames;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/// Authored content that only one backend lowers, before expansion. `C` is the context its
/// callbacks receive and `M` the metadata its hosts and leaves carry.
public sealed interface Placement<C extends ViewContext, M> {

  /// What the content is, as a diagnostic names it.
  String describe();

  /// An element with the backend's own metadata.
  record Host<C extends ViewContext, M>(TagElement host, @Nullable M payload)
      implements Placement<C, M> {
    @Override
    public String describe() {
      return "An element with browser bindings";
    }
  }

  record OfComponent<C extends ViewContext, M>(
      Class<?> type, @Nullable SourceLocation source, Function<C, ? extends Content> expand)
      implements Placement<C, M> {
    @Override
    public String describe() {
      return ClassNames.componentName(type);
    }
  }

  record OfScope<C extends ViewContext, M>(
      ScopeDefinition scope, @Nullable SourceLocation source, Function<C, Host<C, M>> expand)
      implements Placement<C, M> {
    @Override
    public String describe() {
      return ClassNames.componentName(scope.getClass());
    }
  }

  /// A placement only the family's own backend can lower.
  non-sealed interface Extension<C extends ViewContext, M> extends Placement<C, M> {}
}
