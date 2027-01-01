package phase;

import dev.nthings.tessera.browser.NumericBuffer;
import dev.nthings.tessera.browser.NumericWorkers;

/// Each partition owns its evolving ensemble. Only display coordinates and measurements leave it.
public final class Engine implements Swarm.Output {
  private Swarm swarm;
  private NumericBuffer positions;
  private NumericBuffer probe;

  public static void main(String[] args) {
    NumericWorkers.serve(new Engine()::advance);
  }

  private void advance(NumericWorkers.Request batch) {
    var input = batch.input();
    var output = batch.output();
    positions = output.floats("positions").reserve(3 * Swarm.COUNT);
    probe = batch.index() == 0 ? output.doubles("probe") : null;
    if (batch.steps() == 0) {
      positions.reserve(3 * (Swarm.COUNT + (Swarm.HISTORY - 1) * Swarm.RIBBONS));
      swarm = new Swarm(Flow.values()[(int) input.value("system")], batch.index(), this);
    }
    var parameters = input.column("parameters");
    for (int i = 0; i < parameters.size(); i++) swarm.solver.values[i] = parameters.get(i);
    if (input.value("pulse") != 0) swarm.pulse();
    // Preserve the intermediate 60 Hz history when several steps share a display frame.
    for (int i = 0; i < batch.steps(); i++) {
      if (i > 0 && (swarm.tick & 1) == 0) swarm.publish(Swarm.RIBBONS);
      swarm.step();
    }
    swarm.publish(Swarm.COUNT);
  }

  @Override
  public void point(double x, double y, double z) {
    positions.add(x).add(y).add(z);
  }

  @Override
  public void sample(int time, double x, double y, double z) {
    if (probe != null) probe.add(time).add(x).add(y).add(z);
  }
}
