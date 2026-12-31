package dev.nthings.tessera.browser;

import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.internal.authoring.BackendContent;
import dev.nthings.tessera.internal.diagnostic.SourceProvenance;
import dev.nthings.tessera.internal.engine.Placement;
import dev.nthings.tessera.internal.mount.LiveBehavior;
import java.util.function.Function;
import java.util.function.Supplier;

/// Content that only a browser root lowers, as the shared tree carries it. `before` builds what a
/// page shows until the root starts.
record LiveTree(Placement<LiveContext, LiveBehavior> node, Supplier<? extends Content> before)
    implements BackendContent {

  /// Places a component of class `type` whose body `expand` builds in the root's live context.
  static LiveTree component(
      Class<?> type,
      Function<LiveContext, ? extends Content> expand,
      Supplier<? extends Content> before) {
    return new LiveTree(
        new Placement.OfComponent<>(type, SourceProvenance.capture(), expand), before);
  }

  @Override
  public String describe() {
    return node.describe();
  }

  @Override
  public Content still() {
    return before.get();
  }
}
