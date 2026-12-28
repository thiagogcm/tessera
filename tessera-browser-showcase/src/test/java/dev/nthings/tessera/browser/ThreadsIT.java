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
    assertThat(log(session)).hasText(new String[] {"left 3"});
    session.button("Click").click();
    assertThat(session.page().getByRole(AriaRole.STATUS)).hasText("Clicks: 1");
    assertThat(log(session)).hasText(new String[] {"left 3", "left 2", "left 1", "liftoff"});
  }

  @BothEngines
  @DisplayName("threads meet through queues, locks, executors and timers")
  void threadsMeet(Session session) {
    session.open("/threads/");
    session.button("Meet").click();
    assertMet(session);
  }

  @BothEngines
  @DisplayName("a condition refuses the page's own thread, and its queue still serves the others")
  void conditionsRefuseThePage(Session session) {
    session.open("/threads/");
    session.button("Await on the page").click();
    session.awaitError("The page's own thread cannot wait");
    session.button("Take on the page").click();
    session.awaitErrors(2, "The page's own thread cannot wait");
    session.button("Meet").click();
    assertMet(session);
  }

  @BothEngines
  @DisplayName("cancelling a thread, or closing its root, interrupts it")
  void cancellingInterrupts(Session session) {
    session.open("/threads/");
    session.button("Sleep").click();
    assertThat(log(session)).hasText(new String[] {"asleep"});
    session.page().waitForConsoleMessage(() -> session.button("Wake").click());
    assertThat(log(session)).hasText(new String[] {"asleep", "woken"});

    session.button("Sleep").click();
    assertThat(log(session)).hasCount(3);
    session.page().waitForConsoleMessage(() -> session.button("Close threads root").click());
  }

  @BothEngines
  @DisplayName("a failure in a thread, and a wait on the page's own thread, are reported")
  void failuresAreReported(Session session) {
    session.open("/threads/");
    session.button("Fail").click();
    session.awaitError("Simulated thread failure");
    session.button("Wait on the page").click();
    session.awaitError("The page's own thread cannot wait");
    session.button("Click").click();
    assertThat(session.page().getByRole(AriaRole.STATUS)).hasText("Clicks: 1");
  }

  private static void assertMet(Session session) {
    assertThat(log(session))
        .hasText(
            new String[] {
              "producer ends",
              "sum 6, producer TERMINATED",
              "rival WAITING",
              "rival has the lock",
              "answer 42",
              "ticked true",
              "timed out true"
            });
  }

  private static Locator log(Session session) {
    return session.role(AriaRole.LIST, "Log").getByRole(AriaRole.LISTITEM);
  }
}
