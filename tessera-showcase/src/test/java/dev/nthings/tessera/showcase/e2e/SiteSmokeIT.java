package dev.nthings.tessera.showcase.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import dev.nthings.tessera.showcase.ShowcaseSite;
import java.util.List;
import org.junit.jupiter.api.DisplayName;

@DisplayName("Every published page")
class SiteSmokeIT {

  /// WCAG 1.4.12 text spacing: the largest spacing a reader's style sheet may apply.
  private static final String WIDE_TEXT_SPACING =
      """
      * {
        line-height: 1.5 !important;
        letter-spacing: 0.12em !important;
        word-spacing: 0.16em !important;
      }
      p { margin-block-end: 2em !important; }
      """;

  /// Every route, in navigation order.
  static List<String> routes() {
    return ShowcaseSite.createDefinition().routes().stream()
        .map(route -> route.path().value())
        .toList();
  }

  @BrowserTest(cases = "routes")
  @DisplayName("loads completely, shows its heading and images, and fits the window at every width")
  void loadsCompletelyAndFitsTheWindow(Session session, String route) {
    var page = session.width(Session.PHONE_WIDTH).open(route);
    assertComplete(session, "on a phone");
    session.width(Session.DESKTOP_WIDTH);
    assertComplete(session, "on a desktop");
    // 320px is a 1280px window at 400% zoom (WCAG 1.4.10 reflow).
    session.width(320);
    page.addStyleTag(new Page.AddStyleTagOptions().setContent(WIDE_TEXT_SPACING));
    assertComplete(session, "zoomed in with wide text spacing");
  }

  private static void assertComplete(Session session, String view) {
    var page = session.page();
    assertThat(page.getByRole(AriaRole.HEADING, new Page.GetByRoleOptions().setLevel(1)))
        .isVisible();
    for (var image : page.locator("img").all()) {
      image.scrollIntoViewIfNeeded();
      assertThat(image).hasJSProperty("complete", true);
      assertThat(Session.number(image.evaluate("el => el.naturalWidth")))
          .as("decoded width of %s", image.getAttribute("src"))
          .isPositive();
    }
    assertThat(session.fitsViewport()).as("fits the window %s", view).isTrue();
  }
}
