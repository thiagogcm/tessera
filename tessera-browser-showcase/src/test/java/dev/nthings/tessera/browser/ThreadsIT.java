package dev.nthings.tessera.browser;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.options.AriaRole;
import org.junit.jupiter.api.DisplayName;

/// Java threads on WebAssembly stacks of their own, on the threads page.
@DisplayName("Threads")
class ThreadsIT {

  @BothEngines
  @DisplayName("a thread that sleeps shows its progress and leaves the page responsive")
  void sleepingLeavesThePageResponsive(Session session) {
    session.open("/threads/");
    session.button("Count down").click();
    assertThat(log(session).first()).hasText("left 3");
    session.button("Click").click();
    assertThat(session.page().getByRole(AriaRole.STATUS)).hasText("Clicks: 1");
    session.assertList("Log", "left 3", "left 2", "left 1", "liftoff");
  }

  @BothEngines
  @DisplayName("threads meet through queues, locks, executors and timers")
  void threadsMeet(Session session) {
    session.open("/threads/");
    session.button("Meet").click();
    assertThat(log(session)).containsText(new String[] {"sum 6", "answer 42", "ticked true"});
  }

  @BothEngines
  @DisplayName(
      "interrupting a sleeping task releases it and the panel can be closed during a second task")
  void cancellingInterrupts(Session session) {
    session.open("/threads/");
    session.button("Sleep").click();
    session.assertList("Log", "asleep");
    session.button("Wake").click();
    session.assertList("Log", "asleep", "woken");

    session.button("Sleep").click();
    assertThat(log(session)).hasCount(3);
    session.button("Close threads root").click();
    assertThat(session.button("Sleep")).hasCount(0);
  }

  @BothEngines
  @DisplayName("a second sleeper wakes the first, so that none is out of reach")
  void sleepingAgainWakesTheFirstTask(Session session) {
    session.open("/threads/");
    session.button("Sleep").click();
    session.assertList("Log", "asleep");
    session.button("Sleep").click();
    assertThat(log(session)).hasCount(3);
    session.button("Wake").click();
    assertThat(log(session)).hasCount(4);
  }

  private static Locator log(Session session) {
    return session.role(AriaRole.LIST, "Log").getByRole(AriaRole.LISTITEM);
  }
}
