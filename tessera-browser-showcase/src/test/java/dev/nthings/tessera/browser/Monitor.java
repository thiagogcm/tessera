package dev.nthings.tessera.browser;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Page;

/// The checkout monitor of the showcase, opened in a state whose data no longer changes.
final class Monitor {
  private Monitor() {}

  /// The last minute, paused.
  static Page openPaused(Session session) {
    var page = session.open("/monitor/");
    session.button("Pause").click();
    session.button("Follow live").waitFor();
    return page;
  }

  /// The latency spike, from 00:33 to 00:43.
  static Page openSpike(Session session) {
    var page = session.open("/monitor/");
    session.button("Compare spike").click();
    assertThat(session.field("Start")).hasAttribute("aria-valuetext", "00:33");
    return page;
  }

  /// Selects the range from `second` of a minute to `duration` seconds later.
  static void selectRange(Session session, int second, int duration) {
    var start = session.field("Start");
    int offset = Math.floorMod(second - second(start.getAttribute("aria-valuetext")), 60);
    start.fill(Integer.toString(offset));
    // The end counts from one second after the start, so wait until it follows the new start.
    var end = session.field("End");
    assertThat(end).hasAttribute("max", Integer.toString(58 - offset));
    end.fill(Integer.toString(duration - 1));
  }

  /// The seconds of a `mm:ss` clock.
  static int second(String clock) {
    var parts = clock.split(":");
    return 60 * Integer.parseInt(parts[0]) + Integer.parseInt(parts[1]);
  }
}
