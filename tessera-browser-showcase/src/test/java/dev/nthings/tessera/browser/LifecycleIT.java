package dev.nthings.tessera.browser;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;

/// Effects, requests and roots that close, on the lifecycle page. The activity panel, a separate
/// root, lists activity even after the panel closes.
@DisplayName("Lifecycle")
class LifecycleIT {

  @Chromium
  @DisplayName("an effect starts after commit, restarts when its key changes and stops on removal")
  void effectsFollowTheirPlacement(Session session) {
    var page = session.page();
    session.openWithStoppedClock("/lifecycle/", refreshed(session));
    session.button("Start auto-refresh").click();
    page.clock().runFor(100);
    session.assertList("Activity", "auto-refresh 0 started");
    page.clock().runFor(3_000);
    assertThat(refreshed(session)).hasText("Refreshed 3 times");
    page.clock().resume();

    session.button("Restart auto-refresh").click();
    session.assertList(
        "Activity", "auto-refresh 0 started", "auto-refresh 0 stopped", "auto-refresh 1 started");
    session.button("Stop auto-refresh").click();
    session.assertList(
        "Activity",
        "auto-refresh 0 started",
        "auto-refresh 0 stopped",
        "auto-refresh 1 started",
        "auto-refresh 1 stopped");
    var stopped = refreshed(session).textContent();
    page.clock().runFor(5_000);
    assertThat(refreshed(session)).hasText(stopped);
  }

  @BothEngines
  @DisplayName("closing a panel stops its effects and aborts its request without a callback")
  void closingStopsWorkAndAbortsRequests(Session session) {
    var page = session.page();
    page.clock().install();
    var aborted = holdSlowRequests(page);
    session.open("/lifecycle/");
    session.button("Start auto-refresh").click();
    session.button("Load report").click();
    session.assertList("Activity", "auto-refresh 0 started", "report requested");

    session.button("Close").click();
    assertThat(panel(session)).hasCount(0);
    session.assertList(
        "Activity",
        "auto-refresh 0 started",
        "report requested",
        "auto-refresh 0 stopped",
        "panel closed");
    page.waitForCondition(() -> !aborted.isEmpty());
    page.clock().runFor(5_000);
    session.assertList(
        "Activity",
        "auto-refresh 0 started",
        "report requested",
        "auto-refresh 0 stopped",
        "panel closed");
  }

  @BothEngines
  @DisplayName("closing from inside a modal removes it, leaves the page interactive and can reopen")
  void closingFromAModal(Session session) {
    session.open("/lifecycle/");
    session.button("Open settings").click();
    var settings = session.role(AriaRole.DIALOG, "Panel settings");
    assertThat(settings).isVisible();

    session.button("Close panel").click();
    assertThat(panel(session)).hasCount(0);
    assertThat(settings).hasCount(0);
    session.button("Reopen panel").click();
    session.button("Start auto-refresh").click();
    session.assertList("Activity", "panel closed", "auto-refresh 0 started");
  }

  @Chromium
  @DisplayName("removing an effect aborts its request without a callback")
  void removingAnEffectAbortsItsRequest(Session session) {
    var page = session.page();
    var aborted = holdSlowRequests(page);
    session.open("/lifecycle/");
    page.waitForRequest("**/slow", () -> session.button("Load preview").click());
    session.button("Cancel preview").click();
    page.waitForCondition(() -> !aborted.isEmpty());
    session.button("Start auto-refresh").click();
    session.assertList("Activity", "auto-refresh 0 started");
  }

  private static Locator panel(Session session) {
    return session.role(AriaRole.REGION, "Panel");
  }

  private static Locator refreshed(Session session) {
    return panel(session).getByRole(AriaRole.STATUS);
  }

  /// Leaves requests to `/slow` unanswered, and returns those the page aborts as it aborts them.
  private static List<String> holdSlowRequests(Page page) {
    page.route("**/slow", _ -> {});
    var aborted = new ArrayList<String>();
    page.onRequestFailed(request -> {
      if (request.url().endsWith("/slow")) {
        aborted.add(request.url());
      }
    });
    return aborted;
  }
}
