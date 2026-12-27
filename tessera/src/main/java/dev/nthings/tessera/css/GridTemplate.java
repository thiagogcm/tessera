package dev.nthings.tessera.css;

import com.google.errorprone.annotations.CheckReturnValue;
import java.util.LinkedHashSet;
import java.util.Set;

/// One layout of a [ResponsiveGrid]. The area map determines the number of tracks on each axis. By
/// default columns share the available width and rows size to their contents.
@CheckReturnValue
public final class GridTemplate {
  private final GridAreas areas;
  private final TrackList columns;
  private final TrackList rows;
  private final Set<String> omitted;

  private GridTemplate(GridAreas areas, TrackList columns, TrackList rows, Set<String> omitted) {
    this.areas = areas;
    this.columns = columns;
    this.rows = rows;
    this.omitted = Set.copyOf(omitted);
  }

  /// One string per row, with the same rectangle and naming rules as [GridAreas#of].
  public static GridTemplate of(String... rows) {
    var map = GridAreas.of(rows);
    return new GridTemplate(
        map,
        TrackList.of(GridTrack.repeat(map.columnCount(), GridTrack.flexible())),
        TrackList.of(GridTrack.repeat(map.rowCount(), CssLength.auto())),
        Set.of());
  }

  /// Replaces the column sizes. Fixed repeats count their expanded tracks.
  public GridTemplate columns(GridTrack... sizes) {
    return new GridTemplate(areas, checked("columns", areas.columnCount(), sizes), rows, omitted);
  }

  /// Replaces the row sizes. Fixed repeats count their expanded tracks.
  public GridTemplate rows(GridTrack... sizes) {
    return new GridTemplate(areas, columns, checked("rows", areas.rowCount(), sizes), omitted);
  }

  /// Explicitly hides these areas in this layout, including from the accessibility tree. Each name
  /// must be visible in another layout of the grid.
  public GridTemplate omit(String... names) {
    var next = new LinkedHashSet<>(omitted);
    for (var name : names) {
      CssIdent.requireGridName(name);
      if (areas.names().contains(name) || !next.add(name)) {
        throw new IllegalArgumentException("Area already placed or omitted: " + name);
      }
    }
    return new GridTemplate(areas, columns, rows, next);
  }

  GridAreas areas() {
    return areas;
  }

  Set<String> omitted() {
    return omitted;
  }

  void apply(Declarations style) {
    style.grid().gridAreas(areas).gridColumns(columns).gridRows(rows);
  }

  private static TrackList checked(String axis, int expected, GridTrack[] sizes) {
    var tracks = TrackList.of(sizes);
    long actual = 0;
    for (var track : tracks.tracks()) {
      if (track instanceof TrackPattern pattern) {
        if (pattern.count() == 0) {
          throw new IllegalArgumentException("A grid template needs a fixed number of " + axis);
        }
        actual += pattern.count();
      } else {
        actual++;
      }
    }
    if (actual != expected) {
      throw new IllegalArgumentException("Expected " + expected + " " + axis + ", got " + actual);
    }
    return tracks;
  }
}
