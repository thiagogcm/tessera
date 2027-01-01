package dev.nthings.tessera.css;

import static dev.nthings.tessera.css.StyleTarget.put;

/// Display, positioning, flex and grid layout, sizing, overflow, and containers. Part of [Styled].
///
/// @param <SELF> concrete element or style builder type
interface LayoutStyled<SELF extends LayoutStyled<SELF>> extends StyleTarget<SELF> {

  /// `table-layout`. Give the table an inline size for [TableLayout#FIXED] to take effect.
  default SELF tableLayout(TableLayout layout) {
    return put(this, CssProperty.TABLE_LAYOUT, layout);
  }

  /// `display: flex`.
  default SELF flex() {
    return put(this, CssProperty.DISPLAY, "flex");
  }

  /// `display: inline-flex`.
  default SELF inlineFlex() {
    return put(this, CssProperty.DISPLAY, "inline-flex");
  }

  /// `display: grid`.
  default SELF grid() {
    return put(this, CssProperty.DISPLAY, "grid");
  }

  /// `display: block`.
  default SELF block() {
    return put(this, CssProperty.DISPLAY, "block");
  }

  /// `display: inline-block`.
  default SELF inlineBlock() {
    return put(this, CssProperty.DISPLAY, "inline-block");
  }

  /// `visibility`. [Visibility#HIDDEN] preserves layout and hides the element from keyboard focus
  /// and assistive technology. Use [#hidden()] to remove the box from layout.
  default SELF visibility(Visibility visibility) {
    return put(this, CssProperty.VISIBILITY, visibility);
  }

  /// Sets `display: none`, removing the element from layout and the accessibility tree.
  default SELF hidden() {
    return put(this, CssProperty.DISPLAY, "none");
  }

  /// `display: contents`, promoting the element's children into its parent's layout.
  default SELF contents() {
    return put(this, CssProperty.DISPLAY, "contents");
  }

  /// `position: relative`.
  default SELF relative() {
    return put(this, CssProperty.POSITION, "relative");
  }

  /// `position: absolute`.
  default SELF absolute() {
    return put(this, CssProperty.POSITION, "absolute");
  }

  /// `position: fixed`.
  default SELF fixed() {
    return put(this, CssProperty.POSITION, "fixed");
  }

  /// `position: sticky`.
  default SELF sticky() {
    return put(this, CssProperty.POSITION, "sticky");
  }

  /// `inset`: all four insets. Removes the per-side insets.
  default SELF inset(CssLength length) {
    return put(this, CssProperty.INSET, length);
  }

  /// `inset-block-start`.
  default SELF insetBlockStart(CssLength length) {
    return put(this, CssProperty.INSET_BLOCK_START, length);
  }

  /// `inset-block-end`.
  default SELF insetBlockEnd(CssLength length) {
    return put(this, CssProperty.INSET_BLOCK_END, length);
  }

  /// `inset-inline-start`.
  default SELF insetInlineStart(CssLength length) {
    return put(this, CssProperty.INSET_INLINE_START, length);
  }

  /// `inset-inline-end`.
  default SELF insetInlineEnd(CssLength length) {
    return put(this, CssProperty.INSET_INLINE_END, length);
  }

  /// `z-index`.
  default SELF zIndex(int level) {
    return put(this, CssProperty.Z_INDEX, Integer.toString(level));
  }

  /// `overflow` on both axes. Removes [#overflowX(Overflow)] and [#overflowY(Overflow)].
  default SELF overflow(Overflow overflow) {
    return put(this, CssProperty.OVERFLOW, overflow);
  }

  /// `overflow` per axis, as `overflow(Overflow.AUTO, Overflow.CLIP)` for a box that scrolls
  /// sideways only. With `CLIP` on one axis, sticky content follows the scroller around the box on
  /// that axis. Firefox treats that `CLIP` as `HIDDEN`, so there such content scrolls with the box.
  /// Removes [#overflowX(Overflow)] and [#overflowY(Overflow)].
  default SELF overflow(Overflow horizontal, Overflow vertical) {
    return put(this, CssProperty.OVERFLOW, CssText.spaced(horizontal, vertical));
  }

  /// `overflow-x`.
  default SELF overflowX(Overflow overflow) {
    return put(this, CssProperty.OVERFLOW_X, overflow);
  }

  /// `overflow-y`.
  default SELF overflowY(Overflow overflow) {
    return put(this, CssProperty.OVERFLOW_Y, overflow);
  }

  /// `list-style: none`, removing list markers.
  default SELF listStyleNone() {
    return put(this, CssProperty.LIST_STYLE, "none");
  }

  /// `counter-reset: <counter>`, starting the counter at 0 on this element.
  default SELF counterReset(Counter counter) {
    return put(this, CssProperty.COUNTER_RESET, counter);
  }

  /// `counter-increment: <counter>`, adding 1 to the counter on this element.
  default SELF counterIncrement(Counter counter) {
    return put(this, CssProperty.COUNTER_INCREMENT, counter);
  }

  /// Generated content of a `::before`, `::after` or `::scroll-button()` pseudo-element.
  default SELF content(CssContent content) {
    return put(this, CssProperty.CONTENT, content);
  }

  /// `flex-direction: row`.
  default SELF flexRow() {
    return put(this, CssProperty.FLEX_DIRECTION, "row");
  }

  /// `flex-direction: column`.
  default SELF flexCol() {
    return put(this, CssProperty.FLEX_DIRECTION, "column");
  }

  /// `flex-wrap: wrap`.
  default SELF flexWrap() {
    return put(this, CssProperty.FLEX_WRAP, "wrap");
  }

  /// `flex-basis`, the item's size before the flex container distributes space.
  default SELF flexBasis(CssLength length) {
    return put(this, CssProperty.FLEX_BASIS, length);
  }

  /// `align-items: flex-start`.
  default SELF itemsStart() {
    return put(this, CssProperty.ALIGN_ITEMS, "flex-start");
  }

  /// `align-items: center`.
  default SELF itemsCenter() {
    return put(this, CssProperty.ALIGN_ITEMS, "center");
  }

  /// `align-items: flex-end`.
  default SELF itemsEnd() {
    return put(this, CssProperty.ALIGN_ITEMS, "flex-end");
  }

  /// `align-items: stretch`.
  default SELF itemsStretch() {
    return put(this, CssProperty.ALIGN_ITEMS, "stretch");
  }

  /// `align-items: baseline`.
  default SELF itemsBaseline() {
    return put(this, CssProperty.ALIGN_ITEMS, "baseline");
  }

  /// `justify-content: flex-start`.
  default SELF justifyStart() {
    return put(this, CssProperty.JUSTIFY_CONTENT, "flex-start");
  }

  /// `justify-content: center`.
  default SELF justifyCenter() {
    return put(this, CssProperty.JUSTIFY_CONTENT, "center");
  }

  /// `justify-content: flex-end`.
  default SELF justifyEnd() {
    return put(this, CssProperty.JUSTIFY_CONTENT, "flex-end");
  }

  /// `justify-content: space-between`.
  default SELF justifyBetween() {
    return put(this, CssProperty.JUSTIFY_CONTENT, "space-between");
  }

  /// `flex-grow`.
  default SELF flexGrow(int factor) {
    return put(this, CssProperty.FLEX_GROW, Integer.toString(factor));
  }

  /// `flex-shrink`.
  default SELF flexShrink(int factor) {
    return put(this, CssProperty.FLEX_SHRINK, Integer.toString(factor));
  }

  /// `order`, controlling visual order of flex and grid items without changing DOM reading order.
  default SELF order(int position) {
    return put(this, CssProperty.ORDER, Integer.toString(position));
  }

  /// `grid-template-columns`.
  default SELF gridColumns(GridTracks tracks) {
    return put(this, CssProperty.GRID_TEMPLATE_COLUMNS, tracks);
  }

  /// Defines the named regions of a grid. Use [GridAreas#area] to place its children.
  default SELF gridAreas(GridAreas areas) {
    return put(this, CssProperty.GRID_TEMPLATE_AREAS, areas);
  }

  /// `grid-template-rows`.
  default SELF gridRows(GridTracks tracks) {
    return put(this, CssProperty.GRID_TEMPLATE_ROWS, tracks);
  }

  /// A nested grid inheriting the selected parent columns and their line names. Only lines inside
  /// the placement are available to its children.
  default SELF subgridColumns(GridPlacement placement) {
    return grid().gridColumn(placement).gridColumns(TrackList.subgrid());
  }

  /// Sets `display: grid` with rows inherited from the parent grid (`subgrid`), spanning
  /// `trackSpan` of the parent's rows. Throws IllegalArgumentException if `trackSpan` is below 1.
  default SELF subgridRows(int trackSpan) {
    return grid().gridRow(GridPlacement.span(trackSpan)).gridRows(TrackList.subgrid());
  }

  /// `grid-column`: where this item sits among its grid's columns.
  default SELF gridColumn(GridPlacement placement) {
    return put(this, CssProperty.GRID_COLUMN, placement);
  }

  /// `grid-row`: where this item sits among its grid's rows.
  default SELF gridRow(GridPlacement placement) {
    return put(this, CssProperty.GRID_ROW, placement);
  }

  /// Spans `columns` grid columns. Throws IllegalArgumentException if `columns` is below 1.
  default SELF colSpan(int columns) {
    return gridColumn(GridPlacement.span(columns));
  }

  /// Spans `rows` grid rows. Throws IllegalArgumentException if `rows` is below 1.
  default SELF rowSpan(int rows) {
    return gridRow(GridPlacement.span(rows));
  }

  /// A responsive grid emitting `repeat(auto-fit, minmax(min(100%, <minColumnWidth>), 1fr))`: as
  /// many columns as fit, each at least `minColumnWidth` wide without overflowing narrow
  /// containers.
  default SELF gridAutoFit(CssLength minColumnWidth) {
    return grid().gridColumns(TrackList.autoFit(minColumnWidth));
  }

  /// `gap` between rows and columns. Removes [#rowGap(CssLength)] and [#colGap(CssLength)].
  default SELF gap(CssLength length) {
    return put(this, CssProperty.GAP, length);
  }

  /// `row-gap`.
  default SELF rowGap(CssLength length) {
    return put(this, CssProperty.ROW_GAP, length);
  }

  /// `column-gap`.
  default SELF colGap(CssLength length) {
    return put(this, CssProperty.COLUMN_GAP, length);
  }

  /// `inline-size`, the logical width.
  default SELF inlineSize(CssLength length) {
    return put(this, CssProperty.INLINE_SIZE, length);
  }

  /// `inline-size: min-content`: as narrow as the content can be without overflowing, even where
  /// that is wider than the parent. Limit it with [#maxInlineSize(CssLength)].
  default SELF inlineSizeMinContent() {
    return put(this, CssProperty.INLINE_SIZE, "min-content");
  }

  /// `block-size`, the logical height.
  default SELF blockSize(CssLength length) {
    return put(this, CssProperty.BLOCK_SIZE, length);
  }

  /// `min-inline-size`.
  default SELF minInlineSize(CssLength length) {
    return put(this, CssProperty.MIN_INLINE_SIZE, length);
  }

  /// `max-inline-size`.
  default SELF maxInlineSize(CssLength length) {
    return put(this, CssProperty.MAX_INLINE_SIZE, length);
  }

  /// `min-block-size`.
  default SELF minBlockSize(CssLength length) {
    return put(this, CssProperty.MIN_BLOCK_SIZE, length);
  }

  /// `max-block-size`.
  default SELF maxBlockSize(CssLength length) {
    return put(this, CssProperty.MAX_BLOCK_SIZE, length);
  }

  /// `aspect-ratio: <width> / <height>`, such as `16 / 9`. On an `<img>`, it also satisfies the
  /// `image-dimensions` check in place of `width` and `height` attributes. Throws
  /// IllegalArgumentException unless both terms are positive.
  default SELF aspectRatio(int width, int height) {
    if (width < 1 || height < 1) {
      throw new IllegalArgumentException("Aspect ratio terms must be positive");
    }
    return put(this, CssProperty.ASPECT_RATIO, width + " / " + height);
  }

  /// Lets the browser skip laying out and painting this element's contents while they are far from
  /// the viewport (`content-visibility: auto`), so long documents, lists and tables render only
  /// what is near the screen. Until the element first renders it takes `intrinsicBlockSize` as its
  /// block size, and afterwards the size it last rendered at (`contain-intrinsic-block-size: auto
  /// <length>`), so the scrollbar stays steady; estimate the typical rendered size.
  ///
  /// Skipped contents stay in the accessibility tree, the tab order and find-in-page, and render as
  /// soon as they are focused, found or scrolled near. The element contains its layout, style and
  /// paint: it clips what overflows it, such as shadows, and becomes the containing block of
  /// positioned descendants. Its inline size comes from its container, so use it on block-level
  /// sections stacked in the block direction rather than on shrink-to-fit items.
  default SELF contentVisibilityAuto(CssLength intrinsicBlockSize) {
    return styles(style ->
        style
            .put(CssProperty.CONTENT_VISIBILITY, "auto")
            .put(CssProperty.CONTAIN_INTRINSIC_BLOCK_SIZE, "auto " + intrinsicBlockSize.toCss()));
  }

  /// `content-visibility: visible`, which shows the `::details-content` of a closed `<details>`,
  /// for a list that folds only in a narrow layout. Select that pseudo-element in the document
  /// styles: Firefox ignores rules for it in the scope of a component.
  default SELF contentVisible() {
    return put(this, CssProperty.CONTENT_VISIBILITY, "visible");
  }

  /// `object-fit`, for images and other replaced content.
  default SELF objectFit(ObjectFit fit) {
    return put(this, CssProperty.OBJECT_FIT, fit);
  }

  /// Sets the horizontal and vertical offsets of replaced content inside its box. Percentages align
  /// a point in the image with the same point in the box. For a subject specified in source
  /// coordinates use [ImageFocus#crop].
  default SELF objectPosition(CssLength horizontal, CssLength vertical) {
    if (horizontal.toCss().equals("auto") || vertical.toCss().equals("auto")) {
      throw new IllegalArgumentException("Object position needs two lengths or percentages");
    }
    return put(this, CssProperty.OBJECT_POSITION, CssText.spaced(horizontal, vertical));
  }

  /// Makes this element `container`: sets the `container` shorthand to its name, if any, and its
  /// types, replacing any other container declared on the same style. Descendants then match the
  /// container's queries, such as `on(container.atLeast(rem(36)), ...)`. Containment changes layout
  /// (an inline-size container does not size to its content), so declare it only where queries need
  /// it.
  default SELF container(Container container) {
    return put(this, CssProperty.CONTAINER, container.toCss());
  }

  /// `container: none`: this element stops being a size or scroll-state container, so descendants'
  /// queries look past it. Use it to undo a container a component declares.
  default SELF containerNone() {
    return put(this, CssProperty.CONTAINER, "none");
  }

  /// `align-self: start`: the item leaves its container's `align-items`.
  default SELF selfStart() {
    return put(this, CssProperty.ALIGN_SELF, "start");
  }

  /// `align-self: center`.
  default SELF selfCenter() {
    return put(this, CssProperty.ALIGN_SELF, "center");
  }

  /// `align-self: end`.
  default SELF selfEnd() {
    return put(this, CssProperty.ALIGN_SELF, "end");
  }

  /// `align-self: stretch`.
  default SELF selfStretch() {
    return put(this, CssProperty.ALIGN_SELF, "stretch");
  }

  /// `justify-self: start`.
  default SELF justifySelfStart() {
    return put(this, CssProperty.JUSTIFY_SELF, "start");
  }

  /// `justify-self: center`.
  default SELF justifySelfCenter() {
    return put(this, CssProperty.JUSTIFY_SELF, "center");
  }

  /// `justify-self: end`.
  default SELF justifySelfEnd() {
    return put(this, CssProperty.JUSTIFY_SELF, "end");
  }

  /// `justify-self: stretch`.
  default SELF justifySelfStretch() {
    return put(this, CssProperty.JUSTIFY_SELF, "stretch");
  }
}
