package dev.nthings.tessera.browser;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.ReducedMotion;
import java.util.regex.Pattern;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.DisplayName;

@DisplayName("Motion events")
class MotionEventsIT {
  @BothEngines
  void onlyTheIntendedAnimationFinishesTheStamp(Session session) {
    open(session, ReducedMotion.NO_PREFERENCE);
    session.button("Stamp card").click();
    var entries = session.role(AriaRole.LIST, "Motion log").getByRole(AriaRole.LISTITEM);
    assertThat(entries).hasCount(5);
    // Several animations can end in a single frame. Only the intended one can finish the action.
    Assertions.assertThat(entries.allTextContents())
        .containsExactlyInAnyOrder(
            "animationend stamp child 300ms",
            "animationend tessera-fade-in self 500ms",
            "animationend stamp self::after 700ms",
            "animationend stamp self 1250ms",
            "Stamped")
        .containsSequence("animationend stamp self 1250ms", "Stamped");
  }

  @BothEngines
  void cancellingAnAnimationFinishesOnceAndAllowsAnotherStamp(Session session) {
    open(session, ReducedMotion.NO_PREFERENCE);
    var stamp = session.page().locator("#events--stamp");
    // Give the user action time to interrupt even when the browser misses frames.
    stamp.evaluate("node => node.style.animationDuration = '500ms, 60s'");
    session.button("Stamp card").click();
    session
        .page()
        .waitForFunction(
            """
            () => document.querySelector('#events--stamp').getAnimations()
              .some(a => a.animationName === 'stamp' && a.currentTime > 0)
            """);
    session.button("Skip stamp").click();
    assertThat(session.page().getByText(Pattern.compile("^animationcancel stamp self [0-9]+ms$")))
        .hasCount(1);
    assertThat(session.text("Stamped")).hasCount(1);
    stamp.evaluate("node => node.style.removeProperty('animation-duration')");
    session.button("Stamp card").click();
    assertThat(session.text("animationend stamp self 1250ms")).hasCount(1);
    assertThat(session.text("Stamped")).hasCount(2);
  }

  @BothEngines
  void replacingATransitionWaitsForItsSuccessor(Session session) {
    open(session, ReducedMotion.NO_PREFERENCE);
    startSlowMove(session);
    session.button("Return to draft").click();
    var log = session.role(AriaRole.LIST, "Motion log");
    assertThat(log)
        .containsText(
            Pattern.compile(
                "transitioncancel translate self.*transitionend translate self.*In draft"));
    assertThat(session.text("In review")).hasCount(0);
    assertThat(session.text("In draft")).hasCount(1);
    session.button("Send to review").click();
    assertThat(session.text("transitionend translate self 1500ms")).hasCount(1);
    assertThat(session.text("In review")).hasCount(1);
  }

  @BothEngines
  void unchangedAndZeroDurationMovesNeedNoEvent(Session session) {
    open(session, ReducedMotion.NO_PREFERENCE);
    session.button("Return to draft").click();
    session.assertList("Motion log", "In draft");
    session.field("Instant moves").check();
    session.button("Send to review").click();
    session.assertList("Motion log", "In draft", "In review");
  }

  @BothEngines
  void reducedMotionStartsWithoutAWait(Session session) {
    open(session, ReducedMotion.REDUCE);
    session.button("Stamp card").click();
    session.button("Send to review").click();
    session.assertList("Motion log", "Stamped", "In review");
    assertThat(session.page().locator("#events--card")).hasCSS("transition-property", "none");
    assertThat(session.page().locator("#events--card span"))
        .hasCSS("transition-property", "opacity");
  }

  @BothEngines
  void reducingMotionCancelsMovementAndKeepsPlainFeedback(Session session) {
    open(session, ReducedMotion.NO_PREFERENCE);
    startSlowMove(session);
    session
        .page()
        .emulateMedia(new Page.EmulateMediaOptions().setReducedMotion(ReducedMotion.REDUCE));
    var log = session.role(AriaRole.LIST, "Motion log");
    assertThat(log).containsText("transitioncancel translate self");
    assertThat(log).containsText("transitioncancel translate child");
    assertThat(session.page().locator("#events--card")).hasCSS("transition-property", "none");
    assertThat(session.page().locator("#events--card span"))
        .hasCSS("transition-property", "opacity");
    assertThat(log).containsText("transitionend opacity child 2200ms");
    assertThat(session.text("In review")).hasCount(1);
    session.button("Return to draft").click();
    assertThat(session.text("In draft")).hasCount(1);
  }

  private static void open(Session session, ReducedMotion preference) {
    session.page().emulateMedia(new Page.EmulateMediaOptions().setReducedMotion(preference));
    session.open("/events/");
  }

  // Slow the first translation before the next Playwright round trip. Seek to the midpoint
  // so a reverse move has distance to travel. A nonzero rate keeps it running in Firefox.
  // Leave the independent opacity transition and any successor transitions alone.
  private static void startSlowMove(Session session) {
    var page = session.page();
    page.locator("#events--card")
        .evaluate(
            """
            card => {
              card.addEventListener('transitionrun', () => {
                for (const move of card.getAnimations({subtree: true})) {
                  if (move.transitionProperty === 'translate') {
                    move.playbackRate = 0.02;
                    move.currentTime = move.effect.getTiming().duration / 2;
                  }
                }
              }, {once: true});
            }
            """);
    session.button("Send to review").click();
    page.waitForFunction(
        """
        () => document.querySelector('#events--card').getAnimations()
          .some(a => a.transitionProperty === 'translate' && a.playbackRate < 1)
        """);
  }
}
