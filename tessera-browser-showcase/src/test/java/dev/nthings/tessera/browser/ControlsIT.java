package dev.nthings.tessera.browser;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import java.util.List;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.DisplayName;

/// The copy button and the color scheme pickers of a live root. One page has only the root, and the
/// other also has the static scripts, which its fallback brings.
@DisplayName("Portable controls in a live root")
class ControlsIT {
  private static final List<String> PATHS = List.of("/controls/", "/controls/live/");

  /// Opens `path` with a clipboard whose writes wait for the test.
  private static Locator openWithClipboard(Session session, String path) {
    var page = session.page();
    page.navigate("about:blank");
    session.openWithStoppedClock(path, session.button("Next order"));
    page.evaluate(
        """
        () => {
          globalThis.copies = [];
          navigator.clipboard.writeText = text => {
            const copy = Promise.withResolvers();
            copies.push({text, ...copy});
            return copy.promise;
          };
        }
        """);
    return session.button("Copy order");
  }

  private static Object copied(Page page) {
    return page.evaluate("copies.map(copy => copy.text)");
  }

  @BothEngines
  @DisplayName("a click copies the text of the last render once and shows the result for a moment")
  void copies(Session session) {
    for (var path : PATHS) {
      var page = session.page();
      var button = openWithClipboard(session, path);
      session.button("Next order").click();
      page.clock().runFor(100);

      button.click();
      button.click();
      assertThat(button).hasAttribute("aria-busy", "true");
      Assertions.assertThat(copied(page)).as(path).isEqualTo(List.of("order 2"));
      page.evaluate("copies[0].resolve()");
      assertThat(session.text("Copied")).isVisible();
      assertThat(button).not().hasAttribute("aria-busy", "true");

      button.click();
      page.evaluate("copies[1].reject(new Error('denied'))");
      assertThat(session.text("Copy failed")).isVisible();
      assertThat(session.text("Copied")).hasCount(0);
      page.clock().runFor(3000);
      assertThat(session.text("Copy failed")).hasCount(0);
      Assertions.assertThat(copied(page)).isEqualTo(List.of("order 2", "order 2"));
    }
  }

  @BothEngines
  @DisplayName(
      "both pickers change the scheme of the page, agree, and restore it on the next visit")
  void changesTheScheme(Session session) {
    var page = session.page();
    var root = page.locator("html");
    for (var path : PATHS) {
      session.open(path);
      assertThat(session.button("Next order")).isVisible();
      session.button("Color scheme: system").click();
      assertThat(root).hasAttribute("data-color-scheme", "light");
      assertThat(session.button("Color scheme: light")).isVisible();

      // A render declares the name of the first choice again.
      session.button("Next order").click();
      session.button("Choose from a list").click();
      var picker = session.field("Theme");
      assertThat(picker).hasValue("light");
      assertThat(session.button("Color scheme: light")).isVisible();
      picker.selectOption("dark");
      assertThat(root).hasAttribute("data-color-scheme", "dark");
      assertThat(session.button("Color scheme: dark")).isVisible();

      page.reload();
      assertThat(session.button("Next order")).isVisible();
      assertThat(root).hasAttribute("data-color-scheme", "dark");
      session.button("Color scheme: dark").click();
      assertThat(session.button("Color scheme: system")).isVisible();
      Assertions.assertThat(page.evaluate("localStorage.length")).as(path).isEqualTo(0);
    }
  }
}
