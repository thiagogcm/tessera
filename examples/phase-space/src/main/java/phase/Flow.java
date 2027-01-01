package phase;

/// The independent variable has different units in each system. Each RK4 step is 1/120 s of
/// playback at normal speed, independent of display refresh.
enum Flow {
  LORENZ(
      "Lorenz",
      .0045,
      24,
      25,
      .66,
      .14,
      new Dial("σ", "Sigma", 5, 18, 10),
      new Dial("ρ", "Rho", 18, 46, 28),
      new Dial("β", "Beta", 1, 5, 8.0 / 3),
      "σ (y − x)",
      "x (ρ − z) − y",
      "xy − βz"),
  AIZAWA(
      "Aizawa",
      .021,
      1.56,
      .73,
      -.45,
      .57,
      new Dial("a", "Alpha", .75, 1.05, .95),
      new Dial("b", "Beta", .55, .85, .7),
      new Dial("c", "Gamma", .4, .72, .6),
      "(z − b)x − 3.5y",
      "3.5x + (z − b)y",
      "c + az − z³/3 − (x² + y²)(1 + z/4) + 0.1zx³"),
  ROSSLER(
      "Rössler",
      .023,
      12,
      6,
      -.54,
      1.05,
      new Dial("a", "Alpha", .1, .28, .2),
      new Dial("b", "Beta", .1, .5, .2),
      new Dial("c", "Gamma", 3, 9, 5.7),
      "−y − z",
      "x + ay",
      "b + z (x − c)"),
  THOMAS(
      "Thomas",
      .043,
      4.7,
      0,
      .785,
      -.615,
      new Dial("b", "Damping", .12, .26, .19),
      new Dial("u", "Y drive", .8, 1.2, 1),
      new Dial("v", "Z drive", .8, 1.2, 1),
      "u sin(y) − bx",
      "v sin(z) − by",
      "sin(x) − bz");

  static final int PULSE_TICKS = 32;

  double impulse() {
    return switch (this) {
      case LORENZ -> 1;
      case AIZAWA -> .51;
      case ROSSLER -> .65;
      case THOMAS -> .68;
    };
  }

  record Dial(String symbol, String name, double min, double max, double initial) {}

  final String label;
  final double dt, radius, center, yaw, pitch;
  final Dial[] dials;
  final String[] equations;

  Flow(
      String label,
      double dt,
      double radius,
      double center,
      double yaw,
      double pitch,
      Dial a,
      Dial b,
      Dial c,
      String... equations) {
    this.label = label;
    this.dt = dt;
    this.radius = radius;
    this.center = center;
    this.yaw = yaw;
    this.pitch = pitch;
    this.dials = new Dial[] {a, b, c};
    this.equations = equations;
  }

  static final class Vector {
    double x, y, z;

    void set(double x, double y, double z) {
      this.x = x;
      this.y = y;
      this.z = z;
    }
  }

  /// Scratch vectors belong to one solver. The hot loop allocates no stage objects.
  final class Solver {
    final double[] values = {dials[0].initial, dials[1].initial, dials[2].initial};
    private final Vector p = new Vector(), q = new Vector(), r = new Vector(), s = new Vector();

    void derivative(double x, double y, double z, Vector out) {
      double a = values[0], b = values[1], c = values[2];
      switch (Flow.this) {
        case LORENZ -> out.set(a * (y - x), x * (b - z) - y, x * y - c * z);
        case AIZAWA ->
            out.set(
                (z - b) * x - 3.5 * y,
                3.5 * x + (z - b) * y,
                c + a * z - z * z * z / 3 - (x * x + y * y) * (1 + .25 * z) + .1 * z * x * x * x);
        case ROSSLER -> out.set(-y - z, x + a * y, b + z * (x - c));
        case THOMAS ->
            out.set(b * Math.sin(y) - a * x, c * Math.sin(z) - a * y, Math.sin(x) - a * z);
      }
    }

    void step(Vector v, double h) {
      double x = v.x, y = v.y, z = v.z, f = .5 * h;
      derivative(x, y, z, p);
      derivative(x + f * p.x, y + f * p.y, z + f * p.z, q);
      derivative(x + f * q.x, y + f * q.y, z + f * q.z, r);
      derivative(x + h * r.x, y + h * r.y, z + h * r.z, s);
      v.set(
          x + h / 6 * (p.x + 2 * (q.x + r.x) + s.x),
          y + h / 6 * (p.y + 2 * (q.y + r.y) + s.y),
          z + h / 6 * (p.z + 2 * (q.z + r.z) + s.z));
    }
  }
}
