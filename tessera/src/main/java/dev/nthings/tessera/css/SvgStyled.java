package dev.nthings.tessera.css;

import static dev.nthings.tessera.css.StyleTarget.put;

/// Fills and strokes of SVG shapes and text. Part of [Styled]. A style overrides the attribute of
/// the same name, and unlike an attribute it can follow the color scheme and [State].
///
/// @param <SELF> concrete element or style builder type
interface SvgStyled<SELF extends SvgStyled<SELF>> extends StyleTarget<SELF> {

  /// `fill`.
  default SELF fill(CssColor color) {
    return put(this, CssProperty.FILL, color);
  }

  /// `fill: none`, leaving only the stroke.
  default SELF fillNone() {
    return put(this, CssProperty.FILL, "none");
  }

  /// `stroke`.
  default SELF stroke(CssColor color) {
    return put(this, CssProperty.STROKE, color);
  }

  /// Set the color of an SVG gradient stop. Accepts theme colors and custom properties.
  default SELF stopColor(CssColor color) {
    return put(this, CssProperty.STOP_COLOR, color);
  }

  /// Keep stroke widths in screen pixels as the SVG viewBox stretches.
  default SELF nonScalingStroke() {
    return put(this, CssProperty.VECTOR_EFFECT, "non-scaling-stroke");
  }

  /// `stroke-width`, in units of the SVG when given in pixels.
  default SELF strokeWidth(CssLength width) {
    return put(this, CssProperty.STROKE_WIDTH, width);
  }

  /// `stroke-dasharray`: a dash, a gap, and so on, repeated along the line.
  default SELF strokeDashes(CssLength dash, CssLength gap) {
    return put(this, CssProperty.STROKE_DASHARRAY, dash.toCss() + " " + gap.toCss());
  }

  /// Unitless `stroke-dasharray` for SVG shapes normalized with `pathLength="1"`. Both lengths must
  /// be finite and nonnegative.
  default SELF strokeDashes(double dash, double gap) {
    if (!Double.isFinite(dash) || !Double.isFinite(gap) || dash < 0 || gap < 0) {
      throw new IllegalArgumentException("Dash and gap must be finite and nonnegative");
    }
    return put(
        this,
        CssProperty.STROKE_DASHARRAY,
        CssNumber.of(dash).toCss() + " " + CssNumber.of(gap).toCss());
  }

  /// `stroke-dashoffset`: where along the dash pattern the line starts. Animating it moves the
  /// dashes, or draws a line whose dash is as long as the line.
  default SELF strokeDashOffset(CssLength offset) {
    return put(this, CssProperty.STROKE_DASHOFFSET, offset);
  }

  /// Unitless `stroke-dashoffset` for SVG shapes normalized with `pathLength="1"`.
  default SELF strokeDashOffset(double offset) {
    return put(this, CssProperty.STROKE_DASHOFFSET, CssNumber.of(offset));
  }
}
