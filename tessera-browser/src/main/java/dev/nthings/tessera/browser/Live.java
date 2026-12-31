package dev.nthings.tessera.browser;

import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.Placer;
import dev.nthings.tessera.internal.authoring.Composition;
import dev.nthings.tessera.internal.engine.Placement;
import dev.nthings.tessera.internal.live.EffectPlacement;
import dev.nthings.tessera.internal.mount.LiveBehavior;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;

/// Static factories for live content that is not an element: effects and fragments. Wrap elements
/// in [LiveElement] to bind handlers or controlled properties.
public final class Live {

  private Live() {}

  /// Places `effect` at this position, keyed by `key` like [LiveContent#key(String)]. The root
  /// starts it after the first commit that contains it and keeps it running while later renders
  /// place an effect with the same `key` here; a different key disposes it and starts the new one,
  /// so the key names the effect's dependencies. Removing it, or closing the root, disposes it. The
  /// effect emits no markup. The key shares its parent's sibling namespace with keyed children, so
  /// it must differ from every other effect and keyed sibling of that parent (`duplicate-key`).
  /// Throws IllegalArgumentException if `key` is blank.
  public static LiveContent effect(String key, Effect effect) {
    var node =
        new Placement.Keyed<LiveContext, LiveBehavior>(
            key,
            new EffectPlacement<>(
                new LiveBehavior.Reaction(
                    lifetime -> effect.start(new BrowserServices(lifetime)))));
    return new LiveTree(node);
  }

  /// Places live content inside portable components, which accept only portable children: a button
  /// with a handler in a `Card`, or [LiveTabs] in a `Modal`. `layout` builds the portable content
  /// once, now, and receives the placer that turns each live value into a portable child.
  ///
  /// ```java
  /// Live.compose(
  ///     at ->
  ///         Card.of("Order")
  ///             .actions(at.place(LiveElement.of(Button.of("Cancel")).onClick(cancel))));
  /// ```
  public static LiveContent compose(Function<Placer<LiveContent>, ? extends IntoElement> layout) {
    return new LiveTree(new Placement.Composed<>(Composition.of(layout, LiveTree::capture)));
  }

  /// Groups live `children` as siblings without wrapper markup.
  public static LiveContent fragment(LiveContent... children) {
    return fragment(List.of(children));
  }

  /// Groups live `children` as siblings without wrapper markup, in iteration order.
  public static LiveContent fragment(Collection<? extends LiveContent> children) {
    var nodes = new ArrayList<Placement<LiveContext, LiveBehavior>>(children.size());
    for (var child : children) {
      nodes.add(LiveTree.capture(child));
    }
    var node = new Placement.Fragment<>(nodes);
    return new LiveTree(node);
  }

  /// Groups live children from `stream` as siblings without wrapper markup. The stream is consumed.
  public static LiveContent fragment(Stream<? extends LiveContent> stream) {
    return fragment(stream.toList());
  }
}
