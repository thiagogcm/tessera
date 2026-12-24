package dev.nthings.tessera.css;

import dev.nthings.tessera.internal.foundation.Decimals;

/// A percentage from [CssLength#pct(double)], kept as a number because the theme contrast check
/// evaluates `color-mix()` weights.
record CssPercentage(double value) implements CssLength {

  @Override
  public String toCss() {
    return Decimals.format(value) + "%";
  }
}
