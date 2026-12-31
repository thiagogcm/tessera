package dev.nthings.tessera.browser;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.options.AriaRole;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.DisplayName;

@DisplayName("Scheduling updates")
class RenderingIT {
  @BothEngines
  @DisplayName("a click highlights the bar until the timer resets it")
  void timedHighlight(Session session) {
    var page = session.page();
    session.openWithStoppedClock("/services/", session.button("Highlight bar"));
    session.button("Highlight bar").click();
    page.clock().runFor(100);
    assertThat(session.button("Highlighted")).isVisible();
    page.clock().runFor(2_000);
    assertThat(session.button("Highlight bar")).isVisible();
  }

  @BothEngines
  @DisplayName("the width follows the pointer while the reading waits for release")
  void previewAndCommit(Session session) {
    var page = session.open("/services/");
    var slider = session.role(AriaRole.SLIDER, "Bar width");
    slider.scrollIntoViewIfNeeded();
    var bar = page.locator("#services--width-preview");
    // offsetWidth rounds the fractional pixels that browsers retain in computed percentages.
    assertThat(bar).hasJSProperty("offsetWidth", 150);
    var box = slider.boundingBox();
    var mouse = page.mouse();
    var y = box.y + box.height / 2;
    mouse.move(box.x + box.width / 2, y);
    mouse.down();
    for (var position : new double[] {0.25, 0.75}) {
      mouse.move(box.x + box.width * position, y);
      var sample = Integer.parseInt(slider.inputValue());
      if (position < 0.5) {
        Assertions.assertThat(sample).isLessThan(50);
      } else {
        Assertions.assertThat(sample).isGreaterThan(50);
      }
      assertThat(bar).hasJSProperty("offsetWidth", sample * 3);
      assertThat(session.text("Width 50%")).isVisible();
    }
    mouse.up();
    var width = Integer.parseInt(slider.inputValue());
    assertThat(session.text("Width " + width + "%")).isVisible();
    assertThat(bar).hasJSProperty("offsetWidth", width * 3);
    slider.press("ArrowRight");
    assertThat(session.text("Width " + (width + 1) + "%")).isVisible();
    assertThat(bar).hasJSProperty("offsetWidth", (width + 1) * 3);
  }
}
