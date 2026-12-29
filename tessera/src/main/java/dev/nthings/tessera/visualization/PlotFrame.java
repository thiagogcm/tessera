package dev.nthings.tessera.visualization;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

import dev.nthings.tessera.components.Icon;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.SvgTag;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Container;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.GridPlacement;
import dev.nthings.tessera.css.GridTrack;
import dev.nthings.tessera.css.Overflow;
import dev.nthings.tessera.css.TrackList;
import dev.nthings.tessera.css.Transform;
import dev.nthings.tessera.css.WhiteSpace;
import java.util.List;

/// Axes for numeric, category and time plots. Normalized ticks drive both SVG grid lines and
/// unscaled HTML labels. Add marks to [#svg], optionally bind it to browser input, then pass it to
/// [#layout]. Either tick list may be empty. Reuse the frame until the plot or tick density
/// changes.
public record PlotFrame(
    int width, int height, List<? extends Tick<?>> horizontal, List<? extends Tick<?>> vertical) {
  public PlotFrame {
    if (width < 1 || height < 1) {
      throw new IllegalArgumentException("Expected positive frame dimensions");
    }
    horizontal = List.copyOf(horizontal);
    vertical = List.copyOf(vertical);
  }

  static TagElement surface(int width, int height, String label) {
    return Elements.el(SvgTag.SVG)
        .role(Role.IMG)
        .ariaLabel(label)
        .attr("viewBox", "0 0 " + width + " " + height)
        .attr("preserveAspectRatio", "none");
  }

  /// A responsive surface. Override its CSS height freely. Tick positions remain proportional.
  public TagElement svg(String label, CssColor grid) {
    var svg = surface(width, height, label).block().inlineSize(pct(100)).blockSize(px(height));
    for (var tick : vertical) {
      double y = (1 - tick.position()) * height;
      svg.child(Icon.line(0, y, width, y).stroke(grid).nonScalingStroke());
    }
    for (var tick : horizontal) {
      double x = tick.position() * width;
      svg.child(Icon.line(x, 0, x, height).stroke(grid).nonScalingStroke().strokeDashes(2, 4));
    }
    return svg;
  }

  private static final Container AXIS = Container.named("plot-axis", Container.Type.INLINE_SIZE);

  /// A shared horizontal axis for HTML timelines as well as SVG plots. The outer labels stay inside
  /// the plot. Short domains may have unevenly spaced integer ticks.
  public static TagElement labels(List<? extends Tick<?>> ticks) {
    var axis =
        span()
            .attr("dir", "ltr")
            .whiteSpace(WhiteSpace.NOWRAP)
            .relative()
            .block()
            .blockSize(em(1.5))
            .ariaHidden(true);
    axis.container(AXIS);
    ticks = ticks.stream().sorted(java.util.Comparator.comparingDouble(Tick::position)).toList();
    // Measure available inline space in the axis's own font. Keep the outer labels and the
    // closest middle tick for as long as they fit. Grid lines and hit testing never change.
    boolean endpoints =
        ticks.size() > 1 && ticks.getFirst().position() == 0 && ticks.getLast().position() == 1;
    double labelWidth = 1;
    for (var tick : ticks) {
      labelWidth = Math.max(labelWidth, tick.label().length() + 1);
    }
    for (int i = 0; i < ticks.size(); i++) {
      var tick = ticks.get(i);
      double x = tick.position();
      // Never drop the last time on a narrow timeline. Keep each endpoint inside its half
      // when the two labels alone exceed the available width.
      double limit = x == 0 || x == 1 ? (endpoints ? 48 : 100) : 200 * Math.min(x, 1 - x);
      var label =
          span(tick.label())
              .absolute()
              .maxInlineSize(pct(limit))
              .overflow(Overflow.HIDDEN)
              .textOverflowEllipsis()
              .transform(Transform.translateX(pct(x == 0 ? 0 : x == 1 ? -100 : -50)))
              .live(s -> s.insetInlineStart(pct(100 * x)));
      if (i > 0 && !(endpoints && x == 1)) {
        int last = ticks.size() - 1;
        boolean middle = i == last / 2;
        double left = ticks.get(i == last || middle ? 0 : i - 1).position();
        double gap = (x - left) / (left == 0 || x == 1 ? 1.5 : 1);
        if (i < last) {
          double right = ticks.get(middle ? last : i + 1).position();
          gap = Math.min(gap, (right - x) / (right == 1 ? 1.5 : 1));
        }
        if (gap <= 0 || !Double.isFinite(labelWidth / gap)) {
          continue;
        }
        label.on(AXIS.below(em(Math.ceil(labelWidth / gap))), style -> style.hidden());
      }
      axis.child(label);
    }
    return axis;
  }

  private static final GridPlacement BOTH = GridPlacement.between(1, -1);
  private static final GridPlacement PLOT = GridPlacement.at(-2);
  private static final TrackList COLUMNS =
      TrackList.of(GridTrack.maxContent(), GridTrack.flexible());

  /// Align the drawing areas of related plots. Pass the layouts directly, or wrap each layout with
  /// [#panel] for a title and legend. The browser sizes one shared label column, including after a
  /// font change. Use the same horizontal domain and inline padding on each row.
  public static TagElement stack(TagElement... rows) {
    var stack = div().grid().gridColumns(COLUMNS).minInlineSize(zero());
    for (var row : rows) {
      stack.child(row.subgridColumns(BOTH));
    }
    return stack;
  }

  /// Keep a full-width heading above a layout while passing the shared columns through to it.
  public static TagElement panel(TagElement heading, TagElement layout) {
    return div(heading.gridColumn(BOTH), layout.subgridColumns(BOTH))
        .grid()
        .gridColumns(COLUMNS)
        .minInlineSize(zero());
  }

  /// Overlays share the surface's containing block. Style the returned grid to set the axes' font
  /// and color. The widest vertical label determines the first column.
  public TagElement layout(IntoElement surface, IntoElement... overlays) {
    var panel = div(surface, overlays).relative().minInlineSize(zero()).gridColumn(PLOT);
    var grid = div().grid().minInlineSize(zero()).rowGap(em(.75));
    if (!vertical.isEmpty()) {
      var labels = div().grid().pe(em(.75)).ariaHidden(true);
      for (var tick : vertical) {
        labels.child(
            span(tick.label())
                .gridRow(GridPlacement.at(1))
                .gridColumn(GridPlacement.at(1))
                .selfStart()
                .justifySelfEnd()
                .relative()
                .transform(Transform.translateY(pct(-50)))
                .live(s -> s.insetBlockStart(pct(100 * (1 - tick.position())))));
      }
      grid.gridColumns(COLUMNS).child(labels);
    } else {
      grid.gridColumns(TrackList.of(GridTrack.flexible()));
    }
    grid.child(panel);
    if (!horizontal.isEmpty()) {
      grid.child(labels(horizontal).gridColumn(PLOT));
    }
    return grid;
  }
}
