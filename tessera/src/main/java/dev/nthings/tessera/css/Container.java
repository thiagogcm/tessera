package dev.nthings.tessera.css;

import com.google.errorprone.annotations.CheckReturnValue;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/// A query container: declare it on an element with [Styled#container(Container)], then style
/// descendants with its queries, such as `on(cards.atLeast(CssLength.rem(36)), ...)`.
///
/// A [#named] container is matched by name, so its queries skip nearer containers. An [#unnamed]
/// container only has types, and its queries match the nearest ancestor container of the right
/// type. Size queries ([#atLeast], [#below]) need a [Type#INLINE_SIZE] or [Type#SIZE] container;
/// scroll-state queries ([#stuck], [#snapped]) need [Type#SCROLL_STATE].
@CheckReturnValue
public final class Container {

  /// A `container-type` value.
  public enum Type implements CssKeyword {
    /// Queries the inline size; the element no longer sizes its inline axis to its content.
    INLINE_SIZE,
    /// Queries both axes; the element no longer sizes to its content.
    SIZE,
    /// Queries scroll state: whether a sticky element is stuck or a snap target is snapped.
    SCROLL_STATE
  }

  /// An edge a sticky container can be stuck to, for [#stuck(Edge)].
  public enum Edge implements CssKeyword {
    TOP,
    RIGHT,
    BOTTOM,
    LEFT,
    BLOCK_START,
    BLOCK_END,
    INLINE_START,
    INLINE_END
  }

  /// `@container not (...)` is a negated query, not one of a container named `not`.
  private static final Set<String> QUERY_OPERATORS = Set.of("and", "or", "not");

  private final @Nullable String name;
  private final Set<Type> types;

  private Container(@Nullable String name, Type first, Type... rest) {
    var all = EnumSet.of(first, rest);
    if (all.contains(Type.SIZE) && all.contains(Type.INLINE_SIZE)) {
      throw new IllegalArgumentException("A container is SIZE or INLINE_SIZE, not both");
    }
    if (name != null) {
      CssIdent.requirePlain(name, QUERY_OPERATORS);
    }
    this.name = name;
    this.types = all;
  }

  /// A container named `name`, of the given types. Throws IllegalArgumentException if `name` is not
  /// a CSS identifier, starts with `--`, or is `and`, `or`, `not`, `none`, `default` or a CSS-wide
  /// keyword, and if both `SIZE` and `INLINE_SIZE` are given.
  public static Container named(String name, Type first, Type... rest) {
    return new Container(name, first, rest);
  }

  /// An unnamed container of the given types. Its queries match the nearest ancestor container of
  /// the right type, whichever element declared it. Throws IllegalArgumentException if both `SIZE`
  /// and `INLINE_SIZE` are given.
  public static Container unnamed(Type first, Type... rest) {
    return new Container(null, first, rest);
  }

  /// Matches while the container's inline size is at least `minInlineSize`: `@container [name]
  /// (inline-size >= min)`. Paired with [#below(CssLength)] at the same length, the two ranges do
  /// not overlap.
  public Condition.Query atLeast(CssLength minInlineSize) {
    return query("(inline-size >= " + minInlineSize.toCss() + ")");
  }

  /// Matches while the container's inline size is less than `maxInlineSize`: `@container [name]
  /// (inline-size < max)`.
  public Condition.Query below(CssLength maxInlineSize) {
    return query("(inline-size < " + maxInlineSize.toCss() + ")");
  }

  /// Matches `minimum <= inline-size < limit` on a single ancestor. For a checked sequence of
  /// adjacent ranges use [Breakpoints].
  public Condition.Query between(CssLength minimum, CssLength limit) {
    return query("(" + minimum.toCss() + " <= inline-size < " + limit.toCss() + ")");
  }

  boolean supportsInlineSize() {
    return types.contains(Type.INLINE_SIZE) || types.contains(Type.SIZE);
  }

  /// Matches while the sticky container is stuck to `edge`: `scroll-state(stuck: edge)`.
  public Condition.Query stuck(Edge edge) {
    return query("scroll-state(stuck: " + edge.toCss() + ")");
  }

  /// Matches while the container is a snap target snapped on `axis`: `scroll-state(snapped: axis)`.
  public Condition.Query snapped(ScrollAxis axis) {
    return query("scroll-state(snapped: " + axis.toCss() + ")");
  }

  private Condition.Query query(String condition) {
    return new ContainerQuery("@container " + (name == null ? "" : name + " ") + condition);
  }

  /// The `container` value, such as `card / inline-size scroll-state`, with the types in [Type]
  /// order.
  String toCss() {
    return (name == null ? "none" : name) + " / " + CssText.joined(" ", types);
  }

  @Override
  public boolean equals(@Nullable Object other) {
    return other instanceof Container container
        && Objects.equals(container.name, name)
        && container.types.equals(types);
  }

  @Override
  public int hashCode() {
    return Objects.hash(name, types);
  }

  @Override
  public String toString() {
    return toCss();
  }
}
