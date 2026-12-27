package dev.nthings.tessera.css;

/// Layouts for existing elements. Apply a layout with `styles` or pass it to a scoped selector. The
/// author chooses the tags, reading order and any later refinements.
public final class Layout {
  private static final CssLength FULL = CssLength.pct(100);

  private Layout() {}

  /// Paint a decorative `::before` behind the content of a relatively positioned, isolated host.
  /// The decoration fills the padding box, takes the host's `border-radius`, ignores presses and
  /// adds no layout space. Call `rounded` in `paint` for other corners, such as the tighter inner
  /// curve of a host with a thick border. An image has no generated boxes: decorate an element
  /// around it.
  public static StyleBlock backdrop(StyleBlock paint) {
    return s -> s.relative().isolate().before(decoration(-1, paint));
  }

  /// Paint a decorative `::after` over ordinary content at stack level 1. Like [#backdrop], this
  /// sets the host to relative positioning and isolates its descendants.
  public static StyleBlock overlay(StyleBlock paint) {
    return s -> s.relative().isolate().after(decoration(1, paint));
  }

  private static StyleBlock decoration(int level, StyleBlock paint) {
    return s ->
        s.content(CssContent.empty())
            .absolute()
            .inset(CssLength.zero())
            .zIndex(level)
            .css("border-radius", "inherit")
            .pointerEventsNone()
            .styles(paint);
  }

  /// Places children in a column separated by `gap`. Child margins still apply.
  public static StyleBlock stack(CssLength gap) {
    return s -> s.flex().flexCol().gap(gap);
  }

  /// Wraps a row of content-sized items, centering them on the cross axis.
  public static StyleBlock cluster(CssLength gap) {
    return s -> s.flex().flexRow().flexWrap().itemsCenter().gap(gap);
  }

  /// Centers a full-width box with a maximum inline size, without changing text alignment.
  public static StyleBlock center(CssLength measure) {
    return s -> s.inlineSize(FULL).maxInlineSize(measure).mx(CssLength.auto());
  }

  /// A centered reading column, a wider column for figures and full-width bands sharing the same
  /// grid lines. Use a definite inline size and [Styled#rowGap] for vertical rhythm. The gutter is
  /// the minimum inset on each side, capped at a quarter of the available width.
  public static ContentFrame frame(CssLength measure, CssLength wide, CssLength gutter) {
    return new ContentFrame(measure, wide, gutter);
  }

  /// Two children that share a row when both preferred widths and the gap fit. Apply [Sidebar#side]
  /// and [Sidebar#content] to the direct children in either source order.
  public static Sidebar sidebar(CssLength sideWidth, CssLength contentMin, CssLength gap) {
    return new Sidebar(sideWidth, contentMin, gap);
  }

  /// The sidebar takes its requested width and the content takes the rest. When the preferred sizes
  /// would overflow, each child fills its own line. Use a definite container width, border-box
  /// sizing and the gap instead of inline margins.
  public record Sidebar(CssLength sideWidth, CssLength contentMin, CssLength gap)
      implements StyleBlock {
    @Override
    public void configure(Declarations style) {
      style.flex().flexRow().flexWrap().gap(gap);
    }

    /// The narrower panel, often a navigation list or an inspector.
    public StyleBlock side() {
      return flexible(sideWidth);
    }

    /// The primary panel, whose minimum controls when the pair breaks onto two lines.
    public StyleBlock content() {
      return flexible(CssLength.max(contentMin, FULL.minus(sideWidth).minus(gap)));
    }
  }

  /// Keeps all items in a row at or above `threshold` and gives each item a full line below it.
  /// Apply [Switcher#item] to each direct child.
  public static Switcher switcher(CssLength threshold, CssLength gap) {
    return new Switcher(threshold, gap);
  }

  /// A row that switches as a whole according to the available inline size. The threshold should
  /// accommodate all items and gaps. Use equal padding and borders for equal widths.
  public record Switcher(CssLength threshold, CssLength gap) implements StyleBlock {
    @Override
    public void configure(Declarations style) {
      style.flex().flexRow().flexWrap().gap(gap);
    }

    /// The initial basis is 100% below the threshold and zero otherwise. Rounding the shortfall up
    /// in whole container widths also works with fractional sizes and tokens.
    public StyleBlock item() {
      return flexible(CssLength.fluid(CssLength.zero(), threshold.minus(FULL).roundUp(FULL), FULL));
    }
  }

  static StyleBlock flexible(CssLength basis) {
    return s -> s.flexGrow(1).flexShrink(1).flexBasis(basis).minInlineSize(CssLength.zero());
  }
}
