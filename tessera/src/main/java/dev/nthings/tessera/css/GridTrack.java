package dev.nthings.tessera.css;

/// One entry of a [TrackList]: a [CssLength], such as a fixed length or `auto`, or a track built
/// with the static factories.
public sealed interface GridTrack extends CssValue permits CssText, CssLength {

  /// `minmax(0, 1fr)`: an equal share that may shrink below its content.
  static GridTrack flexible() {
    return minmax(CssLength.zero(), fr(1));
  }

  /// A flexible track, `<fraction>fr`.
  static GridTrack fr(double fraction) {
    return CssText.of(fraction, "fr");
  }

  /// `min-content`: the track's smallest content contribution.
  static GridTrack minContent() {
    return new CssText("min-content");
  }

  /// `max-content`: the track's largest content contribution.
  static GridTrack maxContent() {
    return new CssText("max-content");
  }

  /// `minmax(min, max)`.
  static GridTrack minmax(GridTrack min, GridTrack max) {
    return CssText.function("minmax", min, max);
  }

  /// `repeat(<count>, <tracks>)`. Throws IllegalArgumentException if `count` is below 1.
  static GridTrack repeat(int count, GridTrack... tracks) {
    if (count < 1) {
      throw new IllegalArgumentException("Repeat count must be positive: " + count);
    }
    return new CssText("repeat(" + count + ", " + TrackList.of(tracks).toCss() + ")");
  }
}
