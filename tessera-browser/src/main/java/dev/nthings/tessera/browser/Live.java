package dev.nthings.tessera.browser;

import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.internal.live.EffectPlacement;
import dev.nthings.tessera.internal.mount.LiveBehavior;
import java.util.function.Function;
import java.util.function.Supplier;

/// Static factories for live content that is not an element: effects, and content that differs
/// between the page and the running root. Elements take a click handler or a bound value
/// themselves, and [LiveElement] adds any other event.
public final class Live {

  private Live() {}

  /// Places `effect` at this position, keyed by `key` like [Content#key(String)]. The root starts
  /// it after the first commit that contains it and keeps it running while later renders place an
  /// effect with the same `key` here; a different key disposes it and starts the new one, so the
  /// key names the effect's dependencies. Removing it, or closing the root, disposes it. The effect
  /// emits no markup. The key shares its parent's sibling namespace with keyed children, so it must
  /// differ from every other effect and keyed sibling of that parent (`duplicate-key`). Throws
  /// IllegalArgumentException if `key` is blank.
  public static Content effect(String key, Effect effect) {
    return new LiveTree(
            new EffectPlacement<>(
                new LiveBehavior.Reaction(lifetime -> effect.start(new BrowserServices(lifetime)))),
            Elements::empty)
        .key(key);
  }

  /// Shows `live` in a browser root and `still` in its place on the page until the root starts. Use
  /// it where the two differ, such as a start button that becomes a search field: give both the
  /// same scoped id to keep focus. `live` receives the root of this render. Only one side is built.
  public static Content when(
      Supplier<? extends Content> still, Function<BrowserRoot, ? extends Content> live) {
    return LiveTree.component(Live.class, context -> live.apply(context.root()), still);
  }

  /// Shows `live` in a browser root and nothing in its place until the root starts.
  public static Content when(Function<BrowserRoot, ? extends Content> live) {
    return when(Elements::empty, live);
  }
}
