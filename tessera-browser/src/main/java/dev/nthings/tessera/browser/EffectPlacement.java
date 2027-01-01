package dev.nthings.tessera.browser;

import dev.nthings.tessera.internal.engine.Placement;
import dev.nthings.tessera.internal.mount.LiveBehavior;

/// A live leaf that emits nothing and runs `payload` once committed.
record EffectPlacement(LiveBehavior.Reaction payload)
    implements Placement.Extension<LiveContext, LiveBehavior> {

  @Override
  public String describe() {
    return "A browser effect";
  }
}
