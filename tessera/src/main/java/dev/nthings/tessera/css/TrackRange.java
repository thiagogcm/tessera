package dev.nthings.tessera.css;

/// `minmax(min, max)`. CSS accepts neither another range nor a group of tracks as a bound, and a
/// `fr` size only as the maximum.
record TrackRange(GridTrack min, GridTrack max) implements GridTrack {
  TrackRange {
    requireBound(min);
    requireBound(max);
    if (min.toCss().endsWith("fr")) {
      throw new IllegalArgumentException("A minimum track size cannot be flexible: " + min.toCss());
    }
  }

  private static void requireBound(GridTrack bound) {
    TrackPattern.requireSingle(bound);
    if (bound instanceof TrackRange) {
      throw new IllegalArgumentException("A minmax cannot contain another: " + bound.toCss());
    }
  }

  @Override
  public String toCss() {
    return CssText.function("minmax", min, max).toCss();
  }
}
