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
    session.button("Load greeting").click();
    assertThat(status(session)).hasText("Loaded: hello from tessera");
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
    session.field("Draft").fill("Café draft");
    // Observe the write before returning to the event loop.
    Assertions.assertThat(
            session
                .button("Copy draft")
                .evaluate("button => { button.click(); return copies.slice(); }"))
        .isEqualTo(List.of("Café draft"));
    assertThat(status).hasText("copied");
    session.button("Copy draft").click();
    assertThat(status).hasText("not copied: denied");
  }

  @BothEngines
  @DisplayName("unavailable clipboard, synchronous throws and arbitrary rejections reach the view")
  void clipboardFailures(Session session) {
    session.open("/services/");
    copyFails(session, "value: undefined", "Clipboard unavailable");
    copyFails(session, "get() { throw new DOMException('blocked', 'SecurityError'); }", "blocked");
    copyFails(session, "value: {}", "Clipboard unavailable");
    copyFails(session, "value: {writeText() { throw new Error('refused'); }}", "refused");
    copyFails(session, "value: {writeText: () => Promise.reject(null)}", "Clipboard write failed");
    copyFails(session, "value: {writeText: () => Promise.reject('busy')}", "busy");
    copyFails(
        session,
        "value: {writeText: () => Promise.reject(Object.create(null))}",
        "Clipboard write failed");
  }

  private static void copyFails(Session session, String descriptor, String reason) {
    session
        .page()
        .evaluate(
            "() => { Object.defineProperty(navigator, 'clipboard', {configurable: true, "
                + descriptor
                + "}); }");
    session.button("Copy draft").click();
    assertThat(status(session)).hasText("not copied: " + reason);
  }

  @BothEngines
  @DisplayName("a modal opened through the host stays open across updates and returns focus")
  void hostModalsReturnFocus(Session session) {
    session.open("/services/");
    var opener = session.button("Open services dialog");
    opener.click();
    var dialog = session.dialog("Services dialog");
    session.button("Show details").click();
    assertThat(dialog).containsText("Settings apply to this session.");

    session.button("Close services dialog").click();
    assertThat(dialog).isHidden();
    assertThat(opener).isFocused();
  }

  @BothEngines
  @DisplayName("focus returns to the opener a render recreated while the modal was open")
  void focusReturnsToARecreatedOpener(Session session) {
    session.open("/services/");
    session.button("Open services dialog").click();
    session.button("Save settings").click();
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

    session.button("Load greeting").click();
    assertThat(status(session)).hasText("Loaded: hello from tessera");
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
  }

  private static Locator status(Session session) {
    return session.page().getByRole(AriaRole.STATUS);
  }

  @BothEngines
  @DisplayName(
      "editing a copied draft retires old clipboard callbacks and the older feedback timer")
  void newestDraft(Session session) {
    var page = session.page();
    page.clock().install();
    page.addInitScript(
        """
        globalThis.writes = [];
        navigator.clipboard.writeText = () => {
          const write = Promise.withResolvers();
          writes.push(write);
          return write.promise;
        };
        """);
    session.open("/services/");
    var copy = session.button("Copy draft");
    var draft = session.field("Draft");
    copy.click();
    draft.fill("second");
    copy.click();
    page.evaluate("writes[1].resolve()");
    assertThat(status(session)).hasText("copied");
    page.evaluate("writes[0].reject('late')");
    page.clock().fastForward(3000);
    draft.fill("third");
    copy.click();
    page.evaluate("writes[2].resolve()");
    assertThat(status(session)).hasText("copied");
    page.clock().fastForward(1500);
    assertThat(status(session)).hasText("copied");
    page.clock().fastForward(3000);
    assertThat(status(session)).hasText("idle");
    copy.click();
    draft.fill("fourth");
    page.evaluate("writes[3].resolve()");
    assertThat(status(session)).hasText("editing");
  }

  @BothEngines
  @DisplayName("a later request aborts the unfinished one while the panel stays mounted")
  void replacesRequest(Session session) {
    var page = session.open("/services/");
    var delayed = new java.util.ArrayList<com.microsoft.playwright.Route>();
    var failed = new java.util.ArrayList<String>();
    page.route("**/greeting.txt", delayed::add);
    page.onRequestFailed(request -> failed.add(request.url()));
    session.button("Load greeting").click();
    page.waitForCondition(() -> !delayed.isEmpty());
    session.button("Load bytes").click();
    assertThat(status(session)).hasText("Loaded 20000 bytes, CRC-32 efddd36d");
    page.unrouteAll();
    delayed.forEach(com.microsoft.playwright.Route::resume);
    page.waitForCondition(() -> failed.stream().anyMatch(url -> url.endsWith("greeting.txt")));
    assertThat(status(session)).hasText("Loaded 20000 bytes, CRC-32 efddd36d");
  }
}
