package dev.nthings.tessera.browser;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.ReducedMotion;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;

@DisplayName("Lunch counter simulation")
class SimulationIT {
  @BothEngines
  @DisplayName("a reader can explore a paused queue a minute at a time and replay to its peak")
  void stepAndSeek(Session session) {
    var page = session.page();
    page.emulateMedia(new Page.EmulateMediaOptions().setReducedMotion(ReducedMotion.REDUCE));
    session.open("/queue/");
    assertThat(session.button("Play")).isVisible();
    session.button("Next minute").click();
    assertThat(session.text("Minute 1 · 2 waiting")).isVisible();
    session.button("Jump to peak").click();
    assertThat(session.text("Minute 10 · 20 waiting")).isVisible();
    session.button("Next minute").click();
    assertThat(session.text("Minute 11 · 18 waiting")).isVisible();
    session.button("Start over").click();
    assertThat(session.text("Minute 0 · 0 waiting")).isVisible();
    session.button("Play").click();
    assertThat(page.getByText(Pattern.compile("Minute [1-9]"))).isVisible();
  }

  @BothEngines
  @DisplayName("reducing motion pauses the simulation and leaves play under the reader's control")
  void preferenceChange(Session session) {
    var page = session.page();
    page.emulateMedia(new Page.EmulateMediaOptions().setReducedMotion(ReducedMotion.NO_PREFERENCE));
    session.open("/queue/");
    assertThat(session.button("Pause")).isVisible();
    page.emulateMedia(new Page.EmulateMediaOptions().setReducedMotion(ReducedMotion.REDUCE));
    assertThat(session.button("Play")).isVisible();
    page.emulateMedia(new Page.EmulateMediaOptions().setReducedMotion(ReducedMotion.NO_PREFERENCE));
    session.button("Jump to peak").click();
    assertThat(session.text("Minute 10 · 20 waiting")).isVisible();
    assertThat(session.button("Play")).isVisible();
  }
}
