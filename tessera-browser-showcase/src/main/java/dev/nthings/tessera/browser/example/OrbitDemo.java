package dev.nthings.tessera.browser.example;

import static dev.nthings.tessera.css.CssLength.px;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.browser.LiveContext;
import dev.nthings.tessera.browser.ParticleFrame;
import dev.nthings.tessera.browser.ParticlePlot;
import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.Role;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/// Compare two circular orbits from different angles. Each turn contributes 64 samples. The plot
/// retains the last third of a turn, including samples between stops.
final class OrbitDemo {
  private static final int HISTORY = 22;
  private final ElementRef field = ElementRef.scoped("orbits");
  private final ParticleFrame.Builder path = new ParticleFrame.Builder(2, 2);
  private @Nullable ParticlePlot plot;
  private int position;
  private boolean tilted;

  static BrowserRoot mount(String host) {
    return BrowserRoot.mount(host, new OrbitDemo()::view);
  }

  private Content view(LiveContext context) {
    return Elements.section(
        Elements.canvas()
            .id(field)
            .role(Role.IMG)
            .ariaLabel("Two satellites orbiting in perpendicular planes")
            .block()
            .inlineSize(px(300))
            .blockSize(px(300)),
        Ui.button("Advance a quarter turn", () -> advance(16)),
        Ui.button(
            "Preview next position",
            () -> {
              sample(position + 1);
              Objects.requireNonNull(plot).update(path.preview());
              draw();
            }),
        Ui.button(
            "Change angle",
            () -> {
              tilted = !tilted;
              draw();
            }),
        Live.effect(
            "orbits",
            services -> {
              plot = services.element(field).particles(HISTORY);
              plot.background(
                  0x081424,
                  layer -> {
                    double w = layer.width();
                    double h = layer.height();
                    layer.rectangle(0, h / 2, w, 1, 0xffffff, .2);
                    layer.rectangle(w / 2, 0, 1, h, 0xffffff, .2);
                  });
              plot.palette(0x27f3ff, 0xffc738);
              plot.colorAxis(0, 0, 1);
              position = -HISTORY;
              advance(HISTORY);
            }));
  }

  private void sample(int time) {
    double angle = Math.floorMod(time, 64) * (Math.PI / 32);
    double cos = Math.cos(angle);
    double sin = Math.sin(angle);
    path.point(cos, 0, sin);
    path.point(0, cos, -sin);
  }

  private void advance(int steps) {
    for (int i = 0; i < steps; i++) {
      sample(++position);
    }
    Objects.requireNonNull(plot).update(path.build());
    draw();
  }

  private void draw() {
    Objects.requireNonNull(plot)
        .draw(new ParticlePlot.Camera(.55, tilted ? 1.2 : .35, 0, 1), HISTORY - 1);
  }
}
