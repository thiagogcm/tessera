package dev.nthings.tessera.browser;

import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.internal.authoring.BackendContent;
import dev.nthings.tessera.internal.diagnostic.SourceProvenance;
import dev.nthings.tessera.internal.engine.Placement;
import dev.nthings.tessera.internal.mount.LiveBehavior;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/// Content that only a browser root lowers, as the shared tree carries it.
record LiveTree(Placement<LiveContext, LiveBehavior> node) implements BackendContent {

  /// The placement in `content`, or null when it belongs to a document.
  static @Nullable Placement<LiveContext, LiveBehavior> placement(BackendContent content) {
    return content instanceof LiveTree(var node) ? node : null;
  }

  /// Places a component of class `type` whose body `expand` builds in the root's live context.
  static LiveTree component(Class<?> type, Function<LiveContext, ? extends Content> expand) {
    return new LiveTree(new Placement.OfComponent<>(type, SourceProvenance.capture(), expand));
  }

  @Override
  public String describe() {
    return node.describe();
  }
}
