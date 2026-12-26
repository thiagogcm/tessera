package dev.nthings.tessera.css;

/// A group of tracks. Zero denotes a count determined by the browser (auto-fit or subgrid).
record TrackPattern(String toCss, long count) implements GridTrack {
  static void requireSingle(GridTrack track) {
    if (track instanceof TrackPattern) {
      throw new IllegalArgumentException("Expected one track size, got " + track.toCss());
    }
  }
}
