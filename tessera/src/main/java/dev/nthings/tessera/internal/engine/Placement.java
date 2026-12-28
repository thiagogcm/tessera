package dev.nthings.tessera.internal.engine;

import dev.nthings.tessera.core.Element;
import dev.nthings.tessera.core.ScopeDefinition;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.diagnostic.SourceLocation;
import dev.nthings.tessera.internal.authoring.Composition;
import dev.nthings.tessera.internal.authoring.PortableNode;
import java.util.List;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/// Authored content of one backend family before expansion. `C` is the context its callbacks
/// receive and `M` the metadata its hosts and leaves carry.
public sealed interface Placement<C extends ViewContext, M> {

  record Portable<C extends ViewContext, M>(Element element) implements Placement<C, M> {
    @Override
    public Placement<C, M> key(String key) {
      return new Portable<>(element.key(key));
    }
  }

  record Host<C extends ViewContext, M>(
      TagElement host, List<Placement<C, M>> children, @Nullable M payload)
      implements Placement<C, M> {
    public Host {
      children = List.copyOf(children);
    }
  }

  /// A portable layout with content of the family placed in it.
  record Composed<C extends ViewContext, M>(Composition<Placement<C, M>> composition)
      implements Placement<C, M> {}

  record Fragment<C extends ViewContext, M>(List<Placement<C, M>> children)
      implements Placement<C, M> {
    public Fragment {
      children = List.copyOf(children);
    }
  }

  record Keyed<C extends ViewContext, M>(String key, Placement<C, M> content)
      implements Placement<C, M> {
    public Keyed {
      PortableNode.requireKey(key);
    }

    @Override
    public Placement<C, M> key(String key) {
      return new Keyed<>(key, content);
    }
  }

  record OfComponent<C extends ViewContext, M>(
      Class<?> type, @Nullable SourceLocation source, Function<C, Placement<C, M>> expand)
      implements Placement<C, M> {}

  record OfScope<C extends ViewContext, M>(
      ScopeDefinition scope, @Nullable SourceLocation source, Function<C, Host<C, M>> expand)
      implements Placement<C, M> {}

  /// A placement only the family's own backend can lower.
  non-sealed interface Extension<C extends ViewContext, M> extends Placement<C, M> {}

  default Placement<C, M> key(String key) {
    return new Keyed<>(key, this);
  }
}
