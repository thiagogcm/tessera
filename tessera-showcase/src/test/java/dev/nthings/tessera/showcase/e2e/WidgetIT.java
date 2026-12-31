package dev.nthings.tessera.showcase.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.microsoft.playwright.options.AriaRole;
import java.util.List;
import org.junit.jupiter.api.DisplayName;

@DisplayName("Widgets from the keyboard")
class WidgetIT {
  static List<String> modes() {
    return Fixtures.WIDGET_MODES;
  }

  @BrowserTest(cases = "modes")
  @DisplayName("one path through tabs, dialogs and search works in every style")
  void keyboardPath(Session session, String mode) {
    var page = session.width(Session.PHONE_WIDTH).open("/fixtures/widgets-" + mode + "/");
    var keys = page.keyboard();
    keys.press("Tab");
    var first = session.role(AriaRole.TAB, "First");
    var second = session.role(AriaRole.TAB, "Second");
    assertThat(first).isFocused();
    keys.press("ArrowRight");
    assertThat(second).isFocused();
    assertThat(second).hasAttribute("aria-selected", "true");
    assertThat(first).hasAttribute("tabindex", "-1");
    assertThat(second).not().hasCSS("outline-style", "none");
    assertThat(page.getByRole(AriaRole.TABPANEL)).hasCount(1);
    assertThat(session.role(AriaRole.TABPANEL, "Second")).isVisible();
    if (mode.equals("refined")) {
      assertThat(second).hasCSS("outline-offset", "-3px");
      assertThat(second.getByText("!")).hasCSS("font-size", "23px");
    }
    keys.press("Tab");
    assertThat(session.role(AriaRole.TABPANEL, "Second")).isFocused();
    for (var name : List.of("Details", "Options")) {
      keys.press("Tab");
      var trigger = session.button(name);
      assertThat(trigger).isFocused();
      keys.press("Enter");
      var dialog = session.dialog(name);
      assertThat(dialog).isVisible();
      assertThat(dialog.getByRole(AriaRole.BUTTON)).hasAccessibleName("Close");
      if (name.equals("Options")) {
        Session.waitForAnimations(dialog);
        assertThat(Session.box(dialog).x).isCloseTo(0, within(1.0));
      }
      keys.press("Escape");
      assertThat(dialog).isHidden();
      assertThat(trigger).isFocused();
    }
    keys.press("Tab");
    var find = session.button("Find");
    assertThat(find).isFocused();
    keys.press("Enter");
    var query = session.role(AriaRole.SEARCHBOX, "Search query");
    assertThat(query).isFocused();
    assertThat(query).not().hasCSS("outline-style", "none");
    keys.type("second");
    keys.press("ArrowDown");
    assertThat(session.link("Second result")).isFocused();
    assertThat(page.getByRole(AriaRole.LINK)).hasCount(1);
    keys.press("Escape");
    assertThat(find).isFocused();
  }

  @BrowserTest
  @DisplayName("a refinement of a dialog's title, body, header or footer replaces the default")
  void dialogPartsAreRefined(Session session) {
    var page = session.open("/fixtures/widgets-refined/");
    for (var name : List.of("Details", "Options")) {
      session.button(name).click();
      var dialog = session.dialog(name);
      assertThat(dialog.getByRole(AriaRole.HEADING)).hasCSS("font-size", "31px");
      assertThat(dialog.locator(".dialog-body")).hasCSS("row-gap", "7px");
      assertThat(dialog.locator("header, footer")).hasCSS("padding-top", "5px");
      page.keyboard().press("Escape");
      assertThat(dialog).isHidden();
    }
  }

  @BrowserTest
  @DisplayName("tabs and search leave alone the events that content of theirs has handled")
  void handledEventsAreLeftAlone(Session session) {
    var page = session.open("/fixtures/widgets-default/");
    var first = session.role(AriaRole.TAB, "First");
    var second = session.role(AriaRole.TAB, "Second");
    second.evaluate("el => el.addEventListener('click', e => e.preventDefault(), { once: true })");
    second.click();
    assertThat(first).hasAttribute("aria-selected", "true");
    second.click();
    assertThat(second).hasAttribute("aria-selected", "true");
    second.evaluate(
        """
        el => el.dispatchEvent(new KeyboardEvent('keydown',
            { key: 'ArrowLeft', isComposing: true, bubbles: true, cancelable: true }))
        """);
    assertThat(second).hasAttribute("aria-selected", "true");

    session.button("Find").click();
    var query = session.role(AriaRole.SEARCHBOX, "Search query");
    query.evaluate("el => el.addEventListener('keydown', e => e.preventDefault(), { once: true })");
    page.keyboard().press("ArrowDown");
    assertThat(query).isFocused();
    page.keyboard().press("ArrowDown");
    assertThat(session.link("First result")).isFocused();
  }
}
