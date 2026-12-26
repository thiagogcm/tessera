package dev.nthings.tessera.css;

import com.google.errorprone.annotations.CheckReturnValue;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.StringJoiner;

/// An immutable row or column template with unique, case-sensitive names. Each entry names the
/// lines on both sides of its size. A repeated size names the outside of the entire repeat. Use
/// [#track] and [#span] to place items without counting lines or duplicating widths.
///
/// ```java
/// var columns = NamedTracks.of("rail", CssLength.rem(12))
///     .then("article", GridTrack.flexible());
/// var rail = Elements.nav().gridColumn(columns.track("rail"));
/// var title = Elements.h1("Guide").gridColumn(columns.span("rail", "article"));
/// ```
@CheckReturnValue
public record NamedTracks(List<Track> tracks) implements GridTracks {

  /// One named entry. `size` may be a fixed length, a flexible track, a minmax or a repeat.
  public record Track(String name, GridTrack size) {
    public Track {
      CssIdent.requireGridName(name);
      Objects.requireNonNull(size);
    }
  }

  public NamedTracks {
    tracks = List.copyOf(tracks);
    if (tracks.isEmpty()) {
      throw new IllegalArgumentException("A named grid needs at least one track");
    }
    var names = new HashSet<String>();
    for (var track : tracks) {
      if (!names.add(track.name())) {
        throw new IllegalArgumentException("Duplicate grid track: " + track.name());
      }
    }
  }

  /// Starts a template with one track.
  public static NamedTracks of(String name, GridTrack size) {
    return new NamedTracks(List.of(new Track(name, size)));
  }

  /// Returns a new template with another track at the end.
  public NamedTracks then(String name, GridTrack size) {
    var next = new ArrayList<>(tracks);
    next.add(new Track(name, size));
    return new NamedTracks(next);
  }

  /// Covers just this named entry. Throws IllegalArgumentException for an unknown name.
  public GridPlacement track(String name) {
    return span(name, name);
  }

  /// Covers all tracks from `first` through `last`, inclusive. Both names must belong to this
  /// template and follow its order, including when the writing direction is right to left.
  public GridPlacement span(String first, String last) {
    if (index(first) > index(last)) {
      throw new IllegalArgumentException("Reversed grid span: " + first + " to " + last);
    }
    return GridPlacement.between(first + "-start", last + "-end");
  }

  private int index(String name) {
    for (int i = 0; i < tracks.size(); i++) {
      if (tracks.get(i).name().equals(name)) {
        return i;
      }
    }
    throw new IllegalArgumentException("Unknown grid track: " + name);
  }

  @Override
  public String toCss() {
    var css = new StringJoiner(" ", "[", "]");
    for (var track : tracks) {
      css.add(track.name() + "-start] " + track.size().toCss() + " [" + track.name() + "-end");
    }
    return css.toString();
  }
}
