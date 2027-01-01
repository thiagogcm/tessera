package phase;

import java.util.Random;
import phase.Flow.Vector;

/// One independent partition of the ensemble. Every published coordinate comes from this solver.
final class Swarm {
  static final int COUNT = 2048;
  static final int RIBBONS = 64;
  static final int HISTORY = 50;

  interface Output {
    void point(double x, double y, double z);

    void sample(int time, double x, double y, double z);
  }

  private final Output out;

  final Flow flow;
  final Flow.Solver solver;
  final Vector[] cloud = new Vector[COUNT];
  private final Random random;
  long tick;
  long lastPulse = -1000;
  private final double[] impulse = new double[3 * COUNT];

  Swarm(Flow flow, int lane, Output out) {
    this.out = out;
    random = new Random(317 + lane);
    this.flow = flow;
    this.solver = flow.new Solver();
    var seed = new Vector();
    seed.set(.85, .32, .9);
    for (int k = 0; k < 1400 + lane * 6271; k++) solver.step(seed, flow.dt);
    // Space the initial particles along an orbit, then perturb each initial condition.
    for (int i = 0; i < COUNT; i++) {
      for (int j = 0; j < (i < RIBBONS ? 97 : 9); j++) solver.step(seed, flow.dt);
      var v = cloud[i] = new Vector();
      double spread = i < RIBBONS ? .005 : .004 + .08 * Math.pow(random.nextDouble(), 4);
      scatter(v, seed, spread);
      // Lorenz is invariant under (x,y,z) -> (-x,-y,z). Sample both lobes
      // from the start, even if the seed spends many cycles on a single wing.
      if (flow == Flow.LORENZ && (i & 1) != 0) {
        var mirror = cloud[i - 1];
        v.set(-mirror.x, -mirror.y, mirror.z);
      }
    }
    // A real pre-roll for the chart and filaments, without warming the whole ensemble.
    for (int k = -716; k <= 0; k++) {
      if (k <= -HISTORY) {
        advance(cloud[0]);
        advance(cloud[0]);
      } else {
        for (int i = 0; i < RIBBONS; i++) {
          advance(cloud[i]);
          advance(cloud[i]);
        }
        if (k < 0) publish(RIBBONS);
      }
      if ((k & 3) == 0) sample(k / 4);
    }
  }

  private void scatter(Vector v, Vector from, double width) {
    double d = 2 * width * flow.radius;
    v.set(
        from.x + d * (random.nextDouble() - .5),
        from.y + d * (random.nextDouble() - .5),
        from.z + d * (random.nextDouble() - .5));
    if (flow == Flow.ROSSLER) v.z = Math.abs(v.z);
  }

  private void advance(Vector v) {
    solver.step(v, flow.dt);
    double bound = 6 * flow.radius;
    if (!(Math.abs(v.x) < bound && Math.abs(v.y) < bound && Math.abs(v.z) < bound))
      v.set(.85, .32, .9);
  }

  /// A short external forcing term. Use the same seeded random sequence as the scatter so identical
  /// sequences of ticks and button presses are reproducible.
  void pulse() {
    lastPulse = tick;
    for (int i = 0; i < impulse.length; i++)
      impulse[i] = (random.nextDouble() - .5) * flow.radius * .56;
  }

  void step() {
    long age = tick - lastPulse;
    if (age < Flow.PULSE_TICKS) {
      // Raised cosine integrates to one across the pulse.
      double w =
          flow.impulse()
              * (1 - Math.cos(2 * Math.PI * (age + .5) / Flow.PULSE_TICKS))
              / Flow.PULSE_TICKS;
      int i = 0;
      for (var v : cloud) {
        v.x += (.57 * v.x + impulse[i++]) * w;
        v.y += (.57 * v.y + impulse[i++]) * w;
        v.z += (.57 * (v.z - flow.center) + impulse[i++]) * w;
        if (flow == Flow.ROSSLER) v.z = Math.abs(v.z);
      }
    }
    for (var v : cloud) advance(v);
    if ((++tick & 1) != 0) return;
    // Replenish a thin cloud around the continuous probe and ribbon trajectories.
    for (int i = 0; i < 11; i++) {
      var v = cloud[RIBBONS + random.nextInt(COUNT - RIBBONS)];
      scatter(v, cloud[random.nextInt(RIBBONS)], .15 * random.nextDouble());
    }
    if ((tick & 7) == 0) sample(tick / 8);
  }

  private void sample(long t) {
    var v = cloud[0];
    out.sample((int) t, v.x, v.y, v.z);
  }

  void publish(int count) {
    for (int i = 0; i < count; i++) {
      var p = cloud[i];
      out.point(p.x / flow.radius, p.y / flow.radius, (p.z - flow.center) / flow.radius);
    }
  }
}
