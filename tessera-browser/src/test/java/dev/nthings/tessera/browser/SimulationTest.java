package dev.nthings.tessera.browser;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import dev.nthings.tessera.browser.SimulationClock.Batch;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.LongConsumer;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Fixed-step playback")
class SimulationTest {
  private @Nullable LongConsumer pending;
  private final List<Batch> work = new ArrayList<>();
  private final List<Double> draws = new ArrayList<>();
  private boolean busy;

  private Simulation open(SimulationClock clock) {
    var sim =
        new Simulation(
            callback -> pending = callback,
            clock,
            false,
            () -> !busy,
            (_, batch) -> work.add(batch),
            draws::add);
    sim.visible(true);
    return sim;
  }

  private void frame(long millis) {
    var next = Objects.requireNonNull(pending);
    pending = null;
    next.accept(millis * 1_000_000);
  }

  @Test
  @DisplayName("the same model ticks arrive at different presentation rates and playback speeds")
  void cadence() {
    var sim = open(SimulationClock.fixedStep(60));
    frame(0);
    for (int i = 1; i <= 100; i++) {
      frame(i * 10L);
    }
    assertThat(sim.tick()).isEqualTo(60);
    sim.speed(.5);
    frame(1100);
    frame(1300);
    assertThat(sim.tick()).isEqualTo(69);
    assertThat(draws).endsWith(.1, .2);
    sim.speed(2);
    frame(1400);
    assertThat(sim.tick()).isEqualTo(81);
  }

  @Test
  @DisplayName("a delayed worker limits catch-up while independent camera paints keep running")
  void pressure() {
    var sim = open(SimulationClock.fixedStep(100).maxBatch(4));
    frame(0);
    frame(20);
    busy = true;
    frame(35);
    frame(50);
    frame(220);
    assertThat(sim.tick()).isEqualTo(2);
    assertThat(draws).hasSize(5);
    busy = false;
    frame(225);
    frame(230);
    assertThat(work).endsWith(new Batch(1, 6, 4, false), new Batch(1, 7, 1, false));
  }

  @Test
  @DisplayName("a slow first snapshot and a hidden panel contribute no simulation time")
  void preparation() {
    var sim =
        new Simulation(
            callback -> pending = callback,
            SimulationClock.fixedStep(100),
            false,
            () -> !busy,
            (_, batch) -> {
              work.add(batch);
              busy = true;
            },
            draws::add);
    sim.visible(true);
    frame(0);
    assertThat(draws).isEmpty();
    busy = false;
    sim.requestFrame();
    frame(5000);
    frame(5010);
    assertThat(sim.tick()).isOne();
    sim.visible(false);
    busy = false;
    sim.visible(true);
    frame(25000);
    frame(25010);
    assertThat(sim.tick()).isEqualTo(2);
    assertThat(draws).containsExactly(0., .01, 0., .01);
  }

  @Test
  @DisplayName("a reset retires old work immediately and the new paused model receives each step")
  void pendingReset() {
    var sim = open(SimulationClock.fixedStep(60));
    frame(0);
    frame(20);
    var old = work.getLast();
    busy = true;
    sim.pause();
    sim.reset();
    assertThat(sim.generation()).isGreaterThan(old.generation());
    frame(40);
    assertThat(work).endsWith(old);
    busy = false;
    sim.requestFrame();
    frame(80);
    sim.step();
    sim.step();
    frame(90);
    assertThat(work).endsWith(new Batch(2, 0, 0, true), new Batch(2, 2, 2, false));
    assertThat(pending).isNull();
    sim.requestFrame();
    frame(120);
    assertThat(sim.tick()).isEqualTo(2);
  }

  @Test
  @DisplayName("seeking starts from the initial model and replays through a slow consumer")
  void replay() {
    var sim = open(SimulationClock.fixedStep(4).maxBatch(3));
    frame(0);
    sim.seek(7);
    frame(10);
    busy = true;
    frame(20);
    busy = false;
    sim.requestFrame();
    frame(80);
    frame(120);
    assertThat(work)
        .endsWith(
            new Batch(2, 0, 0, true),
            new Batch(2, 3, 3, false),
            new Batch(2, 6, 3, false),
            new Batch(2, 7, 1, false));
    assertThat(pending).isNull();
    assertThat(sim.playing()).isFalse();
    sim.play();
    frame(3040);
    frame(3290);
    assertThat(sim.tick()).isEqualTo(8);
  }

  @Test
  @DisplayName("invalid playback edits leave the current run intact")
  void rejectedEdits() {
    var sim = open(SimulationClock.fixedStep(50));
    frame(0);
    assertThatIllegalArgumentException().isThrownBy(() -> sim.seek(-1));
    assertThatIllegalArgumentException().isThrownBy(() -> sim.speed(Double.NaN));
    assertThatIllegalArgumentException().isThrownBy(() -> sim.speed(0));
    frame(100);
    assertThat(sim.tick()).isEqualTo(5);
  }
}
