package dev.nthings.tessera.view;

import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.internal.view.Placement;

/// A live leaf that emits nothing and runs `payload` once committed.
public record EffectPlacement<C extends ViewContext, M>(M payload)
    implements Placement.Extension<C, M> {}
