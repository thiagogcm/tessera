package dev.nthings.tessera.showcase.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.microsoft.playwright.options.AriaRole;
import java.util.List;

class WidgetIT {
  static List<String> modes() {
    return Fixtures.WIDGET_MODES;
  }

  @BrowserTest(cases = "modes")
  void keyboardPath(Session session, String mode) {
    var page = session.width(390).open("/fixtures/widgets-" + mode + "/");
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
        Session.waitUntil(
            dialog, "el => el.getAnimations().every(a => a.playState === 'finished')");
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
    assertThat(session.role(AriaRole.LINK, "Second result")).isFocused();
    assertThat(page.getByRole(AriaRole.LINK)).hasCount(1);
    keys.press("Escape");
    assertThat(find).isFocused();
  }
}
