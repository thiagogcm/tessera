package dev.nthings.tessera.browser;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;

/// Each settings copy records its outcome in a separate root that outlives the caller.
@DisplayName("Clipboard lifetime")
class ClipboardIT {
  @BothEngines
  @DisplayName("a live effect receives each copy result once")
  void reportsEachResult(Session session) {
    openSettings(session, true);
    session.button("Copy settings").click();
    session.page().evaluate("pending.reject('denied')");
    session.assertList("Activity", "auto-refresh 0 started", "copy failed: denied");
    session.button("Copy settings").click();
    session.page().evaluate("pending.resolve()");
    assertThat(session.dialog("Panel settings")).isHidden();
    session.assertList(
        "Activity", "auto-refresh 0 started", "copy failed: denied", "settings copied");
  }

  @BothEngines
  @DisplayName("removing the effect discards a later success or failure while the panel stays open")
  void removedEffect(Session session) {
    for (var outcome : List.of("pending.resolve()", "pending.reject('late')")) {
      openSettings(session, true);
      session.button("Copy settings").click();
      session.page().keyboard().press("Escape");
      session.button("Stop auto-refresh").click();
      session.assertList("Activity", "auto-refresh 0 started", "auto-refresh 0 stopped");
      session.page().evaluate(outcome);
      session.button("Start auto-refresh").click();
      session.assertList(
          "Activity", "auto-refresh 0 started", "auto-refresh 0 stopped", "auto-refresh 0 started");
    }
  }

  @BothEngines
  @DisplayName("closing the root discards a later success or failure even if the panel reopens")
  void closedRoot(Session session) {
    for (var outcome : List.of("pending.resolve()", "pending.reject('late')")) {
      openSettings(session, false);
      session.button("Copy settings").click();
      session.button("Close panel").click();
      session.assertList("Activity", "panel closed");
      session.button("Reopen panel").click();
      session.page().evaluate(outcome);
      session.button("Start auto-refresh").click();
      session.assertList("Activity", "panel closed", "auto-refresh 0 started");
    }
  }

  @BothEngines
  @DisplayName("an exception in the success callback is reported as an application error")
  void throwingSuccess(Session session) {
    openSettings(session, false);
    session
        .dialog("Panel settings")
        .evaluate("dialog => { dialog.close = () => { throw new Error('close failed'); }; }");
    session.button("Copy settings").click();
    session.page().evaluate("pending.resolve()");
    session.awaitError("close failed");
    session.assertList("Activity", "settings copied");
  }

  private static void openSettings(Session session, boolean refreshing) {
    session
        .open("/lifecycle/")
        .evaluate(
            """
            () => {
              navigator.clipboard.writeText = () => {
                globalThis.pending = Promise.withResolvers();
                return pending.promise;
              };
            }
            """);
    if (refreshing) {
      session.button("Start auto-refresh").click();
      session.assertList("Activity", "auto-refresh 0 started");
    }
    session.button("Open settings").click();
  }
}
