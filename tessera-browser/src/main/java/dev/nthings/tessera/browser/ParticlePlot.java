package dev.nthings.tessera.browser;

import dev.nthings.tessera.internal.dom.ParticleDom;
import java.util.Objects;
import java.util.function.Consumer;
import org.graalvm.webimage.api.JSObject;

/// A luminous point cloud on a committed canvas. Obtain it once from [BrowserElement#particles] in
/// an effect that owns the canvas. [#update] retains world coordinates so [#draw] can reproject a
/// paused scene. Both operations leave the component tree alone.
public final class ParticlePlot {
  /// Angles in radians around the vertical, horizontal and viewing axes, then a positive zoom.
  public record Camera(double yaw, double pitch, double roll, double zoom) {
    public Camera {
      if (!Double.isFinite(yaw)
          || !Double.isFinite(pitch)
          || !Double.isFinite(roll)
          || !Double.isFinite(zoom)
          || zoom <= 0) {
        throw new IllegalArgumentException("Invalid camera");
      }
    }
  }

  private final JSObject renderer;
  private final int history;
  private boolean closed;

  ParticlePlot(JSObject node, int history) {
    if (history < 1) {
      throw new IllegalArgumentException("At least one history sample is required");
    }
    this.history = history;
    renderer = ParticleDom.create(node, history);
  }

  private JSObject renderer() {
    if (closed) {
      throw new IllegalStateException("Particle plot disposed");
    }
    return renderer;
  }

  void close() {
    closed = true;
    ParticleDom.dispose(renderer);
  }

  /// Set evenly spaced, opaque sRGB color stops from low to high position. Each stop is an RGB
  /// integer, for example `0xff8040`.
  public void palette(int... rgb) {
    if (rgb.length < 2) {
      throw new IllegalArgumentException("Provide at least two colors");
    }
    var stops = new StringBuilder();
    for (int color : rgb) {
      requireRgb(color);
      stops.append(Integer.toHexString(0x1000000 | color), 1, 7);
    }
    ParticleDom.palette(renderer(), stops.toString());
  }

  static void requireRgb(int color) {
    if ((color & 0xff000000) != 0) {
      throw new IllegalArgumentException("Expected a 24-bit RGB color");
    }
  }

  /// Select a color by the dot product of the world position and this vector. Values at or below -1
  /// use the first stop, values at or above 1 the last. Defaults to the x coordinate. For example,
  /// use `colorAxis(0, 0, .5)` to map heights from -2 to 2.
  public void colorAxis(double x, double y, double z) {
    if (!Float.isFinite((float) x) || !Float.isFinite((float) y) || !Float.isFinite((float) z)) {
      throw new IllegalArgumentException("Color weights must be finite at display precision");
    }
    ParticleDom.colorAxis(renderer(), x, y, z);
  }

  /// Set the opaque sRGB background. Defaults to black.
  public void background(int rgb) {
    requireRgb(rgb);
    ParticleDom.background(renderer(), rgb, null);
  }

  /// Paint a reference layer in CSS pixels over an opaque sRGB background. The result is cached
  /// across animation and camera changes, rebuilt on resize and included in PNG exports. Call again
  /// when the layer's contents change. The surface is valid only during the callback.
  public void background(int rgb, Consumer<PlotBackdrop> paint) {
    requireRgb(rgb);
    Objects.requireNonNull(paint);
    ParticleDom.background(renderer(), rgb, surface -> PlotBackdrop.paint(surface, paint));
  }

  /// Forget the previous history before switching data sets.
  public void reset() {
    ParticleDom.reset(renderer());
  }

  /// Commit one complete tick. Each partition must have the same counts, sampling cadence and
  /// number of new rows. Changing the partition layout starts a new history.
  public void update(ParticleFrame... partitions) {
    if (partitions.length == 0) {
      throw new IllegalArgumentException("Provide a particle frame");
    }
    var batch = ParticleDom.batch();
    for (var frame : partitions) {
      if (!ParticleDom.add(batch, frame.data())) {
        throw new IllegalArgumentException("Particle partitions have different layouts");
      }
    }
    ParticleDom.commit(renderer(), batch);
  }

  /// Draw up to `segments` intervals per trail. Returns whether a frame changed. A camera change,
  /// new positions, a style change or a resize requests a new draw.
  public boolean draw(Camera camera, int segments) {
    if (segments < 0 || segments >= history) {
      throw new IllegalArgumentException("Trail exceeds history");
    }
    return ParticleDom.draw(
        renderer(), camera.yaw, camera.pitch, camera.roll, camera.zoom, segments);
  }

  /// Start a PNG download from a user action.
  public void savePng(String filename) {
    ParticleDom.save(renderer(), filename);
  }
}
