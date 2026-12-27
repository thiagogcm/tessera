package dev.nthings.tessera.css;

import static dev.nthings.tessera.css.CssLength.fluid;
import static dev.nthings.tessera.css.CssLength.max;
import static dev.nthings.tessera.css.CssLength.min;
import static dev.nthings.tessera.css.CssLength.pct;
import static dev.nthings.tessera.css.CssLength.zero;

import com.google.errorprone.annotations.CheckReturnValue;

/// A page or section grid built with [Layout#frame]. Give every direct child a placement, or the
/// compiler reports `frame-placement`. A band spans the frame and passes all five tracks through to
/// its own children.
///
/// ```java
/// var page = Layout.frame(ch(64), rem(70), rem(1));
/// article().styles(page).rowGap(rem(2)).children(
///     intro.styles(page.content()),
///     photo.styles(page.wide()),
///     section().styles(page.band()).child(quote.styles(page.content())));
/// ```
///
/// The frame fills its containing block. A wider measure than the available space contracts to the
/// gutters. When the wide limit is below the reading measure the two placements coincide. Use
/// [Styled#rowGap] rather than [Styled#gap], which would also separate the columns and break the
/// alignment. Keep horizontal padding on the children. An image smaller than its placement keeps
/// its own width unless you give it an inline size of 100%.
@CheckReturnValue
public final class ContentFrame implements StyleBlock {
  /// Logical edges for [#span]. The browser resolves start and end in the grid's writing direction.
  public enum Edge {
    CONTENT("copy", "copy"),
    WIDE("before", "after"),
    FULL("leading", "trailing");

    private final String first;
    private final String last;

    Edge(String first, String last) {
      this.first = first;
      this.last = last;
    }
  }

  private final NamedTracks columns;

  ContentFrame(CssLength measure, CssLength wide, CssLength gutter) {
    if (measure.toCss().equals("auto")
        || wide.toCss().equals("auto")
        || gutter.toCss().equals("auto")) {
      throw new IllegalArgumentException(
          "A content frame needs lengths for both limits and the gutter");
    }
    var two = CssNumber.of(2);
    var available = pct(100).minus(fluid(zero(), gutter, pct(25)).times(two));
    var copy = fluid(zero(), measure, available);
    // Each inner side track contributes half the additional room for wide content.
    // The two flexible outer tracks divide whatever is left, including the gutters.
    var extra = max(zero(), min(wide, available).minus(max(zero(), measure)).dividedBy(two));
    columns =
        NamedTracks.of("leading", GridTrack.flexible())
            .then("before", extra)
            .then("copy", copy)
            .then("after", extra)
            .then("trailing", GridTrack.flexible());
  }

  @Override
  public void configure(Declarations style) {
    style.grid().gridColumns(columns).markFrameColumns().colGap(zero()).minInlineSize(zero());
  }

  /// Aligns both sides with the reading column.
  public StyleBlock content() {
    return span(Edge.CONTENT, Edge.CONTENT);
  }

  /// Extends on both sides up to the wider limit.
  public StyleBlock wide() {
    return span(Edge.WIDE, Edge.WIDE);
  }

  /// Reaches both edges of the frame, including the gutters.
  public StyleBlock full() {
    return span(Edge.FULL, Edge.FULL);
  }

  /// Aligns the two sides independently. For example, `span(CONTENT, FULL)` aligns with the start
  /// of the text and runs to the inline end of the frame.
  public StyleBlock span(Edge start, Edge end) {
    var placement = columns.span(start.first, end.last);
    return s -> s.gridColumn(placement).minInlineSize(zero());
  }

  /// A full-width column subgrid. Use this frame's placements again inside the band.
  public StyleBlock band() {
    var placement = columns.span(Edge.FULL.first, Edge.FULL.last);
    return s -> s.subgridColumns(placement).markFrameColumns().colGap(zero()).minInlineSize(zero());
  }
}
