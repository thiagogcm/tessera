package dev.nthings.tessera.browser;

/// Fixed-size model steps, independent of how often a browser paints. Reuse this configuration
/// across simulations. Each [BrowserElement#simulate] call has its own playhead.
///
/// @param stepsPerSecond model steps per second at normal speed
/// @param maxBatch maximum steps to send at once, also the limit on overdue real-time steps
public record SimulationClock(int stepsPerSecond, int maxBatch) {
  public SimulationClock {
    if (stepsPerSecond < 1 || maxBatch < 1) {
      throw new IllegalArgumentException("A simulation needs a positive rate and batch size");
    }
  }

  /// By default allow up to a quarter second of model time per batch, at least one step.
  public static SimulationClock fixedStep(int stepsPerSecond) {
    return new SimulationClock(stepsPerSecond, Math.max(1, stepsPerSecond / 4));
  }

  /// Bound how much work the model takes on per frame.
  public SimulationClock maxBatch(int steps) {
    return new SimulationClock(stepsPerSecond, steps);
  }

  /// A reset restores the initial model without taking any steps. Otherwise advance from `tick -
  /// steps` through `tick`, using the same step size regardless of the playback speed. For
  /// asynchronous work, carry the generation with the result and ignore it if the
  /// [Simulation#generation()] has since changed.
  public record Batch(long generation, long tick, int steps, boolean reset) {}
}
