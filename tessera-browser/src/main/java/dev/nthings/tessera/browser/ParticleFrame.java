package dev.nthings.tessera.browser;

import dev.nthings.tessera.internal.dom.ParticleDom;
import org.graalvm.webimage.api.JSObject;

/// A partition of a particle plot at one instant. Build a local frame or take a [#view] of
/// coordinates from a worker. Each frame holds zero or more rows of trail samples, oldest first,
/// then one row of current positions for all particles. The first particles in each partition leave
/// trails. Keep their order stable between frames.
public final class ParticleFrame {
  private final NumericBuffer source;
  private final int length;
  private final JSObject data;

  private ParticleFrame(NumericBuffer source, int particles, int trails, boolean preview) {
    requireLayout(particles, trails);
    this.source = source;
    length = source.size();
    int extra = length / 3 - particles;
    if (length % 3 != 0 || extra < 0 || (trails == 0 ? extra != 0 : extra % trails != 0)) {
      throw new IllegalArgumentException("Incomplete particle frame");
    }
    int rows = trails == 0 ? 0 : extra / trails;
    var frame = ParticleDom.frame(source.view(), particles, trails, rows, preview);
    if (frame == null) {
      throw new IllegalArgumentException("Positions must be finite at display precision");
    }
    data = frame;
  }

  private static void requireLayout(int particles, int trails) {
    if (particles < 1 || trails < 0 || trails > particles) {
      throw new IllegalArgumentException(
          "Expected positive particle count and zero to that many trails");
    }
  }

  /// Borrow a flat sequence of x, y, z triples. Call [ParticlePlot#update] before the source
  /// changes or the worker callback returns. The plot retains its own single precision copy. Set
  /// `preview` to show the last row without adding it to history.
  public static ParticleFrame view(
      NumericBuffer coordinates, int particles, int trails, boolean preview) {
    return new ParticleFrame(coordinates, particles, trails, preview);
  }

  JSObject data() {
    if (source.size() != length) {
      throw new IllegalStateException("Particle coordinates changed after creating the view");
    }
    return data;
  }

  /// Build local frames one point at a time. The builder starts a new frame after each [#build] or
  /// [#preview]. Positions use a unit radius around the origin.
  public static final class Builder {
    private final int particles;
    private final int trails;
    private NumericBuffer coordinates;

    public Builder(int particles, int trails) {
      requireLayout(particles, trails);
      this.particles = particles;
      this.trails = trails;
      coordinates = buffer();
    }

    private NumericBuffer buffer() {
      return new NumericFrame().floats("xyz").reserve(Math.multiplyExact(3, particles));
    }

    public void point(double x, double y, double z) {
      coordinates.add(x).add(y).add(z);
    }

    /// The current positions extend every trail.
    public ParticleFrame build() {
      return finish(false);
    }

    /// Show the current positions transiently between two history samples.
    public ParticleFrame preview() {
      return finish(true);
    }

    private ParticleFrame finish(boolean partial) {
      var frame = ParticleFrame.view(coordinates, particles, trails, partial);
      coordinates = buffer();
      return frame;
    }
  }
}
