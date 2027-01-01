package dev.nthings.tessera.browser.example;

import static dev.nthings.tessera.css.CssLength.pct;

import dev.nthings.tessera.browser.BrowserElement;
import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.BrowserServices;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.browser.LiveContext;
import dev.nthings.tessera.browser.Simulation;
import dev.nthings.tessera.browser.SimulationClock;
import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.css.CssNumber;
import dev.nthings.tessera.css.CustomProperty;
import dev.nthings.tessera.css.Tokens;
import org.jspecify.annotations.Nullable;

/// Model one minute per step. The label changes at model frequency. A preview animates the bar
/// independently, leaving the model and controls untouched.
final class QueueDemo {
  private static final ElementRef PANEL = ElementRef.scoped("counter");
  private static final ElementRef QUEUE = ElementRef.scoped("queue");
  private static final CustomProperty WIDTH = CustomProperty.named("queue-length");
  private @Nullable Simulation run;
  private long minute;
  private int waiting;
  private double displayed;

  static BrowserRoot mount(String host) {
    return BrowserRoot.mount(host, new QueueDemo()::view);
  }

  private Content view(LiveContext context) {
    var root = context.root();
    return Elements.section(
            Elements.h2("Lunch counter"),
            Elements.p(
                "Five people arrive each minute for ten minutes, then one per minute for ten. "
                    + "The pattern repeats. The counter serves three people each minute."),
            Elements.p("Minute " + minute + " · " + waiting + " waiting"),
            Ui.paint(
                Elements.div()
                    .id(QUEUE)
                    .styles(style -> style.customProperty(WIDTH, CssNumber.of(0)))
                    .inlineSize(pct(5).times(CssNumber.property(WIDTH))),
                Tokens.ACCENT_PRIMARY),
            controls(),
            Live.effect("queue", owner -> start(owner, root)))
        .id(PANEL);
  }

  private void start(BrowserServices owner, BrowserRoot root) {
    var bar = owner.element(QUEUE);
    run =
        owner
            .element(PANEL)
            .simulate(
                SimulationClock.fixedStep(4).maxBatch(4),
                batch -> {
                  advance(batch);
                  root.invalidate();
                },
                seconds -> draw(bar, seconds));
    root.invalidate();
  }

  private void draw(BrowserElement bar, double seconds) {
    var state = run;
    double before = displayed;
    if (state == null || state.reducedMotion() || !state.playing()) {
      displayed = waiting;
    } else {
      displayed += Math.clamp(waiting - displayed, -seconds * 16, seconds * 16);
    }
    if (Double.compare(displayed, before) != 0) {
      bar.previewNumber(WIDTH, displayed);
    }
  }

  private Content controls() {
    var state = run;
    if (state == null) {
      return Elements.empty();
    }
    return Elements.div(
        Ui.button(state.playing() ? "Pause" : "Play", state.playing() ? state::pause : state::play),
        Ui.button("Next minute", state::step),
        Ui.button("Jump to peak", () -> state.seek(10)),
        Ui.button("Start over", state::reset));
  }

  private void advance(SimulationClock.Batch batch) {
    if (batch.reset()) {
      minute = 0;
      waiting = 0;
    }
    for (int i = 0; i < batch.steps(); i++) {
      int arrivals = minute % 20 < 10 ? 5 : 1;
      waiting = Math.max(0, waiting + arrivals - 3);
      minute++;
    }
  }
}
