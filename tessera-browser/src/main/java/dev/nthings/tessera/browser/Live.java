package dev.nthings.tessera.browser;

import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.internal.live.EffectPlacement;
import dev.nthings.tessera.internal.mount.LiveBehavior;

/// Static factories for live content that is not an element. Wrap elements in [LiveElement] to bind
/// handlers or controlled properties.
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
                new LiveBehavior.Reaction(lifetime -> effect.start(new BrowserServices(lifetime)))))
        .key(key);
  }
}
