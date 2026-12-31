package dev.nthings.tessera.internal.live;

import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.internal.engine.Placement;

/// A live leaf that emits nothing and runs `payload` once committed.
public record EffectPlacement<C extends ViewContext, M>(M payload)
    implements Placement.Extension<C, M> {

  @Override
  public String describe() {
    return "A browser effect";
  }
}
