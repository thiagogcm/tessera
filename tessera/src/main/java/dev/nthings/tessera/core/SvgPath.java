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

  /// Draw to an absolute x coordinate without repeating the current y.
  public SvgPath horizontalTo(double x) {
    return axis('H', x);
  }

  /// Draw to an absolute y coordinate without repeating the current x.
  public SvgPath verticalTo(double y) {
    return axis('V', y);
  }

  private SvgPath axis(char command, double coordinate) {
    check(coordinate);
    commands.append(command);
    Decimals.append(commands, coordinate);
    return this;
  }

  public SvgPath curveTo(double cx1, double cy1, double cx2, double cy2, double x, double y) {
    check(cx1, cy1);
    check(cx2, cy2);
    check(x, y);
    pair('C', cx1, cy1);
    pair(' ', cx2, cy2);
    pair(' ', x, y);
    return this;
  }

  public SvgPath close() {
    commands.append('Z');
    return this;
  }

  private SvgPath append(char command, double x, double y) {
    check(x, y);
    pair(command, x, y);
    return this;
  }

  private static void check(double x, double y) {
    check(x);
    check(y);
  }

  private static void check(double coordinate) {
    if (!Double.isFinite(coordinate)) {
      throw new IllegalArgumentException("Use finite coordinates in an SVG path");
    }
  }

  private void pair(char command, double x, double y) {
    commands.append(command);
    Decimals.append(commands, x);
    commands.append(' ');
    Decimals.append(commands, y);
  }

  public TagElement path() {
    return Elements.el(SvgTag.PATH).attr("d", commands.toString());
  }
}
