package dev.nthings.tessera.css;

import static dev.nthings.tessera.css.StyleTarget.put;

/// Scroll behavior, snapping, and scrollbars. Part of [Styled].
///
/// @param <SELF> concrete element or style builder type
interface ScrollStyled<SELF extends ScrollStyled<SELF>> extends StyleTarget<SELF> {

  /// Makes this scrolling box the source for [Animation#scrollProgress(Keyframes, ScrollTimeline)].
  default SELF scrollTimeline(ScrollTimeline name, TimelineAxis axis) {
    return put(this, CssProperty.SCROLL_TIMELINE, name.toCss() + " " + axis.toCss());
  }

  /// Lets sibling sources and consumers share the named timelines under this ancestor. Give each
  /// name exactly one source in the scope.
  default SELF timelineScope(ScrollTimeline first, ScrollTimeline... others) {
    var names = new java.util.StringJoiner(", ").add(first.toCss());
    for (var other : others) {
      names.add(other.toCss());
    }
    return put(this, CssProperty.TIMELINE_SCOPE, names.toString());
  }

  /// `overflow-anchor: none`: content changes above the viewport no longer adjust the scroll
  /// position.
  default SELF overflowAnchorNone() {
    return put(this, CssProperty.OVERFLOW_ANCHOR, "none");
  }

  /// `scroll-behavior: smooth` for fragment links and programmatic scrolls in this scroller.
  default SELF scrollBehaviorSmooth() {
    return put(this, CssProperty.SCROLL_BEHAVIOR, "smooth");
  }

  /// `scroll-snap-type: <axis> mandatory`, on the scroller: it always rests on a snap child.
  default SELF scrollSnapMandatory(ScrollAxis axis) {
    return put(this, CssProperty.SCROLL_SNAP_TYPE, axis.toCss() + " mandatory");
  }

  /// `scroll-snap-align`, on a snap child.
  default SELF scrollSnapAlign(SnapAlign align) {
    return put(this, CssProperty.SCROLL_SNAP_ALIGN, align);
  }

  /// `scroll-margin-block-start`: space kept above the element when it is scrolled into view, such
  /// as below a sticky header.
  default SELF scrollMarginBlockStart(CssLength length) {
    return put(this, CssProperty.SCROLL_MARGIN_BLOCK_START, length);
  }

  /// `scroll-margin-block-end`: space kept below the element when it is scrolled into view, such as
  /// the height of a panel over the end of the page.
  default SELF scrollMarginBlockEnd(CssLength length) {
    return put(this, CssProperty.SCROLL_MARGIN_BLOCK_END, length);
  }

  /// `scroll-target-group: auto`: same-page links inside become scroll markers, so the one for the
  /// visible target matches `:target-current`.
  default SELF scrollTargetGroupAuto() {
    return put(this, CssProperty.SCROLL_TARGET_GROUP, "auto");
  }

  /// `scroll-marker-group`: where the scroller's generated `::scroll-marker`s are placed.
  default SELF scrollMarkerGroup(ScrollMarkerGroup position) {
    return put(this, CssProperty.SCROLL_MARKER_GROUP, position);
  }

  /// `overscroll-behavior-x`.
  default SELF overscrollBehaviorX(Overscroll behavior) {
    return put(this, CssProperty.OVERSCROLL_BEHAVIOR_X, behavior);
  }

  /// `scrollbar-gutter`, controlling space reserved for a classic scrollbar.
  default SELF scrollbarGutter(ScrollbarGutter gutter) {
    return put(this, CssProperty.SCROLLBAR_GUTTER, gutter);
  }

  /// `scrollbar-width: none`, hiding the scrollbar while keeping the element scrollable.
  default SELF scrollbarWidthNone() {
    return put(this, CssProperty.SCROLLBAR_WIDTH, "none");
  }

  /// `scroll-padding-block-start`, on the scroller: space kept above whatever it scrolls to, such
  /// as the height of a sticky header.
  default SELF scrollPaddingBlockStart(CssLength length) {
    return put(this, CssProperty.SCROLL_PADDING_BLOCK_START, length);
  }

  /// `scrollbar-color`: the colors of the scrollbar's thumb and track.
  default SELF scrollbarColor(CssColor thumb, CssColor track) {
    return put(this, CssProperty.SCROLLBAR_COLOR, thumb.toCss() + " " + track.toCss());
  }
}
