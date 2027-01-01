package dev.nthings.tessera.browser;

import dev.nthings.tessera.internal.dom.Dom;
import dev.nthings.tessera.internal.dom.ParticleDom;
import java.util.function.Consumer;
import org.graalvm.webimage.api.JSObject;
import org.jspecify.annotations.Nullable;

/// A static screen-space layer behind a particle plot. Coordinates start at the top left in CSS
/// pixels. Colors are 24-bit sRGB integers and opacity ranges from zero to one.
public final class PlotBackdrop {
  private @Nullable JSObject layer;
  private final double width;
  private final double height;

  private PlotBackdrop(JSObject surface) {
    layer = surface;
    width = Dom.number(surface, "width");
    height = Dom.number(surface, "height");
  }

  static void paint(JSObject surface, Consumer<PlotBackdrop> paint) {
    var backdrop = new PlotBackdrop(surface);
    try {
      paint.accept(backdrop);
    } finally {
      backdrop.layer = null;
    }
  }

  public double width() {
    return width;
  }

  public double height() {
    return height;
  }

  /// Fill a rectangle starting at the given corner.
  public void rectangle(double x, double y, double w, double h, int rgb, double opacity) {
    if (!Double.isFinite(w) || !Double.isFinite(h)) {
      throw new IllegalArgumentException("Expected finite rectangle dimensions");
    }
    ParticleDom.rectangle(surface(x, y, rgb, opacity), x, y, w, h, rgb, opacity);
  }

  /// Fade from a solid color at the center to transparent at the given radius.
  public void radial(double x, double y, double radius, int rgb, double opacity) {
    if (!Double.isFinite(radius) || radius <= 0) {
      throw new IllegalArgumentException("Expected a positive radius");
    }
    ParticleDom.radial(surface(x, y, rgb, opacity), x, y, radius, rgb, opacity);
  }

  private JSObject surface(double x, double y, int rgb, double opacity) {
    if (layer == null) {
      throw new IllegalStateException("Backdrop painting finished");
    }
    ParticlePlot.requireRgb(rgb);
    if (!Double.isFinite(x) || !Double.isFinite(y) || !(opacity >= 0 && opacity <= 1)) {
      throw new IllegalArgumentException("Expected finite coordinates and an opacity in [0, 1]");
    }
    return layer;
  }
}
