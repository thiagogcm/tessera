package dev.nthings.tessera.browser;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import java.util.List;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.DisplayName;

/// Browser services a root reaches through element references, on the services page.
@DisplayName("Browser services")
class BrowserServicesIT {

  @BothEngines
  @DisplayName("a value a frame callback advances renders within that frame")
  void frameCallbacksRenderInTheirFrame(Session session) {
    var page = session.page();
    // Counts the animation frame callbacks during which the meter's rendered width changes.
    page.addInitScript(
        """
        const request = window.requestAnimationFrame.bind(window);
        const width = () => {
          const meter = document.querySelector('[aria-label="Upload progress"]');
          return meter ? getComputedStyle(meter).inlineSize : null;
        };
        globalThis.meterFrames = 0;
        window.requestAnimationFrame = callback => request(time => {
          const before = width();
          try {
            callback(time);
          } finally {
            if (width() !== before) globalThis.meterFrames++;
          }
        });
        """);
    session.open("/");
    session.button("Animate progress").click();
    assertThat(session.role(AriaRole.PROGRESSBAR, "Upload progress"))
        .hasCSS("inline-size", "120px");
    Assertions.assertThat(page.evaluate("globalThis.meterFrames")).isEqualTo(120);
  }

  @BothEngines
  @DisplayName("text requests deliver their body and report HTTP failures by status")
  void textRequestsComplete(Session session) {
    session.open("/services/");
    var status = status(session);
    session.button("Load greeting").click();
    assertThat(status).hasText("Loaded: hello from tessera");
    session.expectError("404");
    session.button("Load missing page").click();
    assertThat(status).hasText("Failed with HTTP 404");
  }

  @BothEngines
  @DisplayName("byte requests deliver every byte as it is, and Java computes their checksum")
  void byteRequestsComplete(Session session) {
    session.open("/services/");
    var status = status(session);
    session.button("Load bytes").click();
    assertThat(status).hasText("Loaded 20000 bytes, CRC-32 efddd36d");
    session.expectError("404");
    session.button("Load missing bytes").click();
    assertThat(status).hasText("Failed with HTTP 404");
  }

  @BothEngines
  @DisplayName("a text selection made through a reference survives updates")
  void selectionsSurviveUpdates(Session session) {
    session.open("/services/");
    session.button("Select first word").click();
    session.button("Re-render services").click();
    session.button("Read selection").click();
    assertThat(status(session)).hasText("selection 0-5");
  }

  @BothEngines
  @DisplayName("scrolling to a reference stops as soon as all of it, with its margin, is visible")
  void scrollsIntoView(Session session) {
    var page = session.page();
    session.open("/services/");
    var end = session.text("The end of the services");
    assertThat(end).not().isInViewport();
    session.button("Show the end").click();
    assertThat(end).isInViewport();
    var space = "node => Math.round(innerHeight - node.getBoundingClientRect().bottom)";
    page.waitForCondition(() -> end.evaluate(space).equals(32));
  }

  @BothEngines
  @DisplayName("copied text reaches the clipboard, and a refusal reaches the application")
  void copiesText(Session session) {
    // The engines grant the clipboard differently, so the page stands in for it.
    session
        .page()
        .addInitScript(
            """
            globalThis.copies = [];
            navigator.clipboard.writeText = text => {
              if (globalThis.copies.length) return Promise.reject(new Error("denied"));
              globalThis.copies.push(text);
              return Promise.resolve();
            };
            """);
    session.open("/services/");
    var status = status(session);
    session.button("Copy draft").click();
    assertThat(status).hasText("copied");
    Assertions.assertThat(session.page().evaluate("globalThis.copies"))
        .isEqualTo(List.of("Hello services"));
    session.button("Copy draft").click();
    assertThat(status).hasText("not copied: denied");
  }

  @BothEngines
  @DisplayName("a modal opened through the host stays open across updates and returns focus")
  void hostModalsReturnFocus(Session session) {
    session.open("/services/");
    var opener = session.button("Open services dialog");
    opener.click();
    var dialog = session.dialog("Services dialog");
    assertThat(dialog).isVisible();
    var renders = dialog.getByText("Renders:").textContent();
    session.button("Re-render inside dialog").click();
    assertThat(dialog.getByText("Renders:")).not().hasText(renders);
    assertThat(dialog).isVisible();

    session.button("Close services dialog").click();
    assertThat(dialog).isHidden();
    assertThat(opener).isFocused();
  }

  @BothEngines
  @DisplayName("focus returns to the opener a render recreated while the modal was open")
  void focusReturnsToARecreatedOpener(Session session) {
    session.open("/services/");
    session.button("Open services dialog").click();
    session.button("Close and replace opener").click();
    assertThat(session.dialog("Services dialog")).isHidden();
    assertThat(session.button("Open services dialog")).isFocused();
  }

  @BothEngines
  @DisplayName("an open popover and playing media survive updates and stop when the root closes")
  void popoverAndMediaFollowTheRoot(Session session) {
    var page = session.page();
    session.open("/services/");
    var status = status(session);
    session.button("Toggle menu").click();
    var menu = page.getByText("Menu", new Page.GetByTextOptions().setExact(true));
    assertThat(menu).isVisible();
    session.button("Play audio").click();
    assertThat(status).hasText("playing");
    page.waitForFunction("document.querySelector('audio').currentTime > 0");

    session.button("Re-render services").click();
    assertThat(menu).isVisible();
    session.button("Read media").click();
    assertThat(status).hasText("media paused=false advanced=true");

    var audio = page.locator("audio").elementHandle();
    session.button("Close services root").click();
    assertThat(session.button("Toggle menu")).hasCount(0);
    assertThat(menu).hasCount(0);
    page.waitForCondition(() -> Boolean.TRUE.equals(audio.evaluate("audio => audio.paused")));
  }

  @BothEngines
  @DisplayName("a timer opens a modal through a reference the application keeps")
  void timersOpenModalsThroughOwnedReferences(Session session) {
    var page = session.page();
    page.clock().install();
    session.open("/services/");
    session.button("Remind me in 5 seconds").click();
    page.clock().runFor(5_000);
    var reminder = session.dialog("Confirm later");
    assertThat(reminder).isVisible();
    page.keyboard().press("Escape");
    assertThat(reminder).isHidden();

    // A reference from an earlier render no longer resolves: reported, and nothing opens.
    session.button("Remind me through a stale reference").click();
    page.clock().runFor(5_000);
    session.awaitError("not bound");
    assertThat(session.dialog("Stale later")).isHidden();
    Assertions.assertThat(session.errors()).hasSize(1);
  }

  private static Locator status(Session session) {
    return session.page().getByRole(AriaRole.STATUS);
  }
}
