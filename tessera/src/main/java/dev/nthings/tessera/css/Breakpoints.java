package dev.nthings.tessera.css;

import com.google.errorprone.annotations.CheckReturnValue;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/// A reusable partition of one container's inline size into named modes. Each boundary belongs to
/// the mode that starts there, including at fractional widths. The order is the order of [#at]
/// calls, independent of the enum's declaration order.
///
/// ```java
/// enum View { STACKED, SIDE, FULL }
/// var frame = Container.named("guide", Container.Type.INLINE_SIZE);
/// var sizes = Breakpoints.of(frame, View.STACKED)
///     .at(CssLength.rem(36), View.SIDE)
///     .at(CssLength.rem(60), View.FULL);
/// div().container(frame).child(
///     div().responsive(sizes, (mode, s) -> s.grid().gridColumns(TrackList.equal(switch (mode) {
///       case STACKED -> 1;
///       case SIDE -> 2;
///       case FULL -> 3;
///     }))));
/// ```
///
/// The container must be an ancestor of the styled elements. No mode matches without a qualifying
/// container. Put shared declarations outside the responsive callback.
@CheckReturnValue
public final class Breakpoints<M extends Enum<M>> {
  private static final Pattern LENGTH = Pattern.compile("([0-9]+(?:\\.[0-9]+)?)(px|em|rem)");
  private final Container container;
  private final List<M> modes;
  private final List<Boundary> boundaries;

  private Breakpoints(Container container, List<M> modes, List<Boundary> boundaries) {
    this.container = container;
    this.modes = List.copyOf(modes);
    this.boundaries = List.copyOf(boundaries);
  }

  /// Starts with one mode covering every inline size, including zero.
  public static <M extends Enum<M>> Breakpoints<M> of(Container container, M first) {
    if (!container.supportsInlineSize()) {
      throw new IllegalArgumentException("Breakpoints require an inline-size or size container");
    }
    return new Breakpoints<>(container, List.of(first), List.of());
  }

  /// Returns a new partition with `mode` starting at `minimum`. Use increasing positive lengths in
  /// one unit (px, em or rem). The check uses the serialized CSS value, so boundaries that round to
  /// the same number are rejected. For independent conditions with mixed units or calculations use
  /// [Container#atLeast] and [Container#below].
  public Breakpoints<M> at(CssLength minimum, M mode) {
    if (modes.contains(Objects.requireNonNull(mode))) {
      throw new IllegalArgumentException("Duplicate breakpoint mode: " + mode);
    }
    var next = Boundary.of(minimum);
    if (!boundaries.isEmpty()) {
      var last = boundaries.getLast();
      if (!last.unit.equals(next.unit) || last.value.compareTo(next.value) >= 0) {
        throw new IllegalArgumentException(
            "Breakpoints must increase in the same unit: "
                + last.length.toCss()
                + " then "
                + minimum.toCss());
      }
    }
    var names = new ArrayList<>(modes);
    names.add(mode);
    var edges = new ArrayList<>(boundaries);
    edges.add(next);
    return new Breakpoints<>(container, names, edges);
  }

  /// The container whose size selects the active mode.
  public Container container() {
    return container;
  }

  /// Registered modes from narrowest to widest.
  public List<M> modes() {
    return modes;
  }

  /// Matches just this mode. Throws for a mode absent from this partition.
  public Condition.Query only(M mode) {
    int index = indexOf(mode);
    if (index == boundaries.size()) {
      return atLeast(mode);
    }
    return index == 0
        ? container.below(boundaries.getFirst().length)
        : container.between(boundaries.get(index - 1).length, boundaries.get(index).length);
  }

  /// Matches this mode and all wider modes.
  public Condition.Query atLeast(M mode) {
    int index = indexOf(mode);
    return container.atLeast(index == 0 ? CssLength.zero() : boundaries.get(index - 1).length);
  }

  /// Matches all narrower modes. Throws for the first mode, which has no narrower range.
  public Condition.Query below(M mode) {
    int index = indexOf(mode);
    if (index == 0) {
      throw new IllegalArgumentException("No mode below " + mode);
    }
    return container.below(boundaries.get(index - 1).length);
  }

  private int indexOf(M mode) {
    int index = modes.indexOf(mode);
    if (index < 0) {
      throw new IllegalArgumentException("Unknown breakpoint mode: " + mode);
    }
    return index;
  }

  private record Boundary(CssLength length, BigDecimal value, String unit) {
    static Boundary of(CssLength length) {
      var matcher = LENGTH.matcher(length.toCss());
      if (matcher.matches()) {
        var value = new BigDecimal(Objects.requireNonNull(matcher.group(1)));
        if (value.signum() > 0) {
          return new Boundary(length, value, Objects.requireNonNull(matcher.group(2)));
        }
      }
      throw new IllegalArgumentException(
          "Expected a positive px, em or rem breakpoint: " + length.toCss());
    }
  }
}
