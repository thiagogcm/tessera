package dev.nthings.tessera.browser;

import dev.nthings.tessera.internal.diagnostic.SourceProvenance;
import dev.nthings.tessera.internal.engine.Placement;
import dev.nthings.tessera.internal.mount.LiveBehavior;
import java.util.function.Function;

/// Live content lowered at the place that authored it, ready for a parent or a browser root. Only
/// the live builders of this package create one; a custom live builder implements [LiveContent] and
/// returns the tree of the content it builds.
public final class LiveTree implements LiveContent {
  private final Placement<LiveContext, LiveBehavior> node;

  LiveTree(Placement<LiveContext, LiveBehavior> node) {
    this.node = node;
  }

  static Placement<LiveContext, LiveBehavior> capture(LiveContent content) {
    return content.intoLiveTree().node;
  }

  /// Places a component of class `type` whose body `expand` builds in the root's live context.
  static LiveTree component(Class<?> type, Function<LiveContext, LiveContent> expand) {
    return new LiveTree(
        new Placement.OfComponent<>(
            type, SourceProvenance.capture(), context -> capture(expand.apply(context))));
  }

  @Override
  public LiveTree intoLiveTree() {
    return this;
  }
}
