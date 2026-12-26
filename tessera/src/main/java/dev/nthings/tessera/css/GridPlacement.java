package dev.nthings.tessera.css;

/// A `grid-row` or `grid-column` placement: a line, a span, or a range. Applied with
/// [Styled#gridColumn(GridPlacement)] or [Styled#gridRow(GridPlacement)]. Build values with the
/// static factories.
public sealed interface GridPlacement extends CssValue permits CssText {

  /// A single grid line, as `<line>`: 1-based, or negative to count from the end. Throws
  /// IllegalArgumentException if `line` is 0.
  static GridPlacement at(int line) {
    if (line == 0) {
      throw new IllegalArgumentException("Grid lines are numbered from 1 or -1");
    }
    return new CssText(Integer.toString(line));
  }

  /// A named line from an authored template. With [NamedTracks], prefer its checked placements so a
  /// misspelled name fails before the browser creates implicit tracks.
  static GridPlacement at(String line) {
    CssIdent.requireGridName(line);
    return new CssText(line);
  }

  /// Runs between two named lines in an authored template.
  static GridPlacement between(String startLine, String endLine) {
    return range(at(startLine), at(endLine));
  }

  /// `span <tracks>`. Throws IllegalArgumentException if `tracks` is below 1.
  static GridPlacement span(int tracks) {
    if (tracks < 1) {
      throw new IllegalArgumentException("A span covers at least one track: " + tracks);
    }
    return new CssText("span " + tracks);
  }

  /// Runs from line `startLine` to line `endLine`, as `startLine / endLine`. Throws
  /// IllegalArgumentException if either line is 0.
  static GridPlacement between(int startLine, int endLine) {
    return range(at(startLine), at(endLine));
  }

  /// Starts at line `startLine` and covers `tracks` tracks, as `startLine / span tracks`. Throws
  /// IllegalArgumentException if `startLine` is 0 or `tracks` is below 1.
  static GridPlacement from(int startLine, int tracks) {
    return range(at(startLine), span(tracks));
  }

  private static GridPlacement range(GridPlacement start, GridPlacement end) {
    return new CssText(start.toCss() + " / " + end.toCss());
  }
}
