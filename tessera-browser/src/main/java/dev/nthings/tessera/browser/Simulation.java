package dev.nthings.tessera.browser;

import dev.nthings.tessera.browser.SimulationClock.Batch;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleConsumer;
import java.util.function.LongConsumer;

/// Playback of a fixed-step model on a visible element. Create in an effect with
/// [BrowserElement#simulate]. Interactions and model completions can request another paint while
/// paused. Removing the effect releases the simulation.
public final class Simulation {
  @FunctionalInterface
  interface Frames {
    void submit(LongConsumer frame);
  }

  private enum Stage {
    RESET,
    PREPARING,
    ACTIVE
  }

  private static final double NANOS = 1_000_000_000.;
  private final Frames frames;
  private final LongConsumer next = this::frame;
  private final SimulationClock clock;
  private final BooleanSupplier ready;
  private final BiConsumer<Simulation, Batch> advance;
  private final DoubleConsumer draw;

  private boolean visible;
  private boolean reducedMotion;
  private boolean playing;
  private double speed = 1;
  private long generation = 1;
  private long tick;

  private Stage stage = Stage.RESET;
  private long remaining;
  private boolean anchored;
  private long previous;
  private double credit;

  Simulation(
      Frames frames,
      SimulationClock clock,
      boolean reducedMotion,
      BooleanSupplier ready,
      BiConsumer<Simulation, Batch> advance,
      DoubleConsumer draw) {
    this.frames = frames;
    this.clock = clock;
    this.ready = ready;
    this.advance = advance;
    this.draw = draw;
    this.reducedMotion = reducedMotion;
    playing = !reducedMotion;
  }

  /// Whether automatic stepping is enabled. Going offscreen temporarily suspends it without
  /// changing the user's choice.
  public boolean playing() {
    return playing;
  }

  /// Whether the user requested reduced motion. Explicit play remains available.
  public boolean reducedMotion() {
    return reducedMotion;
  }

  void reducedMotion(boolean reduced) {
    reducedMotion = reduced;
    if (reduced) {
      pause();
    }
  }

  void visible(boolean shown) {
    visible = shown;
    unanchor();
    requestFrame();
  }

  /// Resume after any requested steps finish, without catching up for time spent paused.
  public void play() {
    playing = true;
    requestFrame();
  }

  /// Stop automatic advancement and cancel queued steps. Work already dispatched can finish.
  public void pause() {
    playing = false;
    remaining = 0;
    unanchor();
    requestFrame();
  }

  /// Pause and queue one model step. Multiple presses before the next frame all count.
  public void step() {
    if (playing) {
      pause();
    }
    remaining = Math.incrementExact(remaining);
    requestFrame();
  }

  /// Play at a positive, finite multiple of the normal rate. Each step still covers the same model
  /// time.
  public void speed(double factor) {
    if (!Double.isFinite(factor) || factor <= 0) {
      throw new IllegalArgumentException("Playback speed must be finite and positive");
    }
    speed = factor;
  }

  /// Start a new generation at zero, keeping speed and play state. Even a paused model receives a
  /// reset once it is ready.
  public void reset() {
    generation = Math.incrementExact(generation);
    tick = 0;
    remaining = 0;
    stage = Stage.RESET;
    credit = 0;
    unanchor();
    requestFrame();
  }

  /// Pause, restore the initial model, then replay through the requested tick in bounded batches.
  /// The model must restore its initial state on a reset and reproduce its inputs at the same
  /// ticks. The clock keeps no snapshots.
  public void seek(long target) {
    if (target < 0) {
      throw new IllegalArgumentException("Cannot seek before tick zero");
    }
    playing = false;
    reset();
    remaining = target;
  }

  /// Changes immediately on reset or seek, before any new work is sent.
  public long generation() {
    return generation;
  }

  /// Last model tick dispatched in the current generation. A result may still be in flight.
  public long tick() {
    return tick;
  }

  /// Ask for a paint, including while paused. Multiple requests in one frame coalesce. Call when
  /// the model becomes ready again or when its presentation changes.
  public void requestFrame() {
    if (visible) {
      frames.submit(next);
    }
  }

  private void unanchor() {
    anchored = false;
    credit %= NANOS;
  }

  private void frame(long nanos) {
    boolean available = ready.getAsBoolean();
    if (stage == Stage.RESET) {
      if (!available) {
        return;
      }
      stage = Stage.PREPARING;
      advance.accept(this, new Batch(generation, 0, 0, true));
      if (!visible || stage == Stage.RESET) {
        return;
      }
      available = ready.getAsBoolean();
    }
    // Preparing a new model can take many frames. Begin timing only once its snapshot arrives.
    if (stage == Stage.PREPARING && !available) {
      return;
    }
    stage = Stage.ACTIVE;
    long elapsed = anchored ? nanos - previous : 0;
    previous = nanos;
    anchored = playing && remaining == 0;
    if (anchored) {
      // Keep fractions of a step across frames. One step costs NANOS, so ordinary integer
      // frequencies do not require rounding a period (e.g. 60 Hz) to integral nanoseconds.
      double due = credit + elapsed * speed * clock.stepsPerSecond();
      double limit = clock.maxBatch() * NANOS;
      credit = due < limit ? due : limit + (Double.isFinite(due) ? due % NANOS : 0);
    }
    if (available) {
      dispatch();
      if (!visible || stage != Stage.ACTIVE) {
        return;
      }
    }
    draw.accept(elapsed / NANOS);
    if (playing || (remaining > 0 && available)) {
      requestFrame();
    }
  }

  private void dispatch() {
    int steps;
    if (remaining > 0) {
      steps = (int) Math.min(clock.maxBatch(), remaining);
      remaining -= steps;
    } else {
      steps = (int) (credit / NANOS);
      credit -= steps * NANOS;
    }
    if (steps > 0) {
      tick = Math.addExact(tick, steps);
      advance.accept(this, new Batch(generation, tick, steps, false));
    }
  }
}
