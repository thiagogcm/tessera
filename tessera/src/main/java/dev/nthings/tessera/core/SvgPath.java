package dev.nthings.tessera.core;

import dev.nthings.tessera.internal.foundation.Decimals;

/// Builds SVG paths in absolute user units. [#path()] takes a snapshot. Keep its [TagElement#ref]
/// for text along the curve and use [TagElement#markerEnd] for a directed edge.
public final class SvgPath {
  private final StringBuilder commands = new StringBuilder();

  private SvgPath(double x, double y) {
    append('M', x, y);
  }

  public static SvgPath from(double x, double y) {
    return new SvgPath(x, y);
  }

  /// Connect two points with a cubic curve whose ends are horizontal.
  public static SvgPath horizontal(double x1, double y1, double x2, double y2) {
    double mid = x1 * .5 + x2 * .5;
    return from(x1, y1).curveTo(mid, y1, mid, y2, x2, y2);
  }

  /// Start a disconnected subpath, for example after missing samples.
  public SvgPath moveTo(double x, double y) {
    return append('M', x, y);
  }

  public SvgPath lineTo(double x, double y) {
    return append('L', x, y);
  }

  public SvgPath curveTo(double cx1, double cy1, double cx2, double cy2, double x, double y) {
    return append('C', cx1, cy1, cx2, cy2, x, y);
  }

  public SvgPath close() {
    commands.append('Z');
    return this;
  }

  private SvgPath append(char command, double... values) {
    for (double value : values) {
      if (!Double.isFinite(value)) {
        throw new IllegalArgumentException("Use finite coordinates in an SVG path");
      }
    }
    commands.append(command);
    for (int i = 0; i < values.length; i++) {
      if (i > 0) {
        commands.append(' ');
      }
      commands.append(Decimals.format(values[i]));
    }
    return this;
  }

  public TagElement path() {
    return Elements.el(SvgTag.PATH).attr("d", commands.toString());
  }
}
