package dev.nthings.tessera.browser;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.ForcedColors;
import com.microsoft.playwright.options.ReducedMotion;
import org.assertj.core.api.Assertions;

class BuildIT {
  @BothEngines
  void linksAndReadableTimingsRemainBeforeStartup(Session session) {
    var page = session.open("/build/static/");
    var graph = page.locator(".dependencies");
    assertThat(graph.locator("textPath")).hasText("38 s spare");
    graph.locator("a[href$=task-lint]").click();
    assertThat(page.locator(":target")).containsText("38 s of slack");
    assertThat(page.locator("[role=list] a")).hasCount(7);
  }

  @BothEngines
  void pinsAFilteredTaskWhileFollowingKeyboardAndPointerPreviews(Session session) {
    var page = session.open("/build/");
    var graph = page.locator(".dependencies");
    var rows = page.locator("[role=list]");
    var inspector = page.locator("[role=status]");
    assertThat(inspector).containsText("Web Image");
    var lint = graph.locator("a[href$=task-lint]");
    lint.focus();
    assertThat(graph.locator("[role=tooltip]:visible")).containsText("Lint");
    assertThat(inspector).containsText("Web Image");
    lint.press("Enter");
    assertThat(inspector).containsText("38 s of slack");
    assertThat(rows.locator("[aria-current]")).containsText("Lint");
    session.button("Critical path").click();
    assertThat(rows.locator("a")).hasCount(5);
    assertThat(session.text("Outside the visible tasks")).isVisible();
    session.button("Zoom to task").click();
    assertThat(rows.locator("[aria-current]")).containsText("Lint");
    assertThat(session.field("Start")).hasAttribute("aria-valuetext", "6 s");
    assertThat(session.field("End")).hasAttribute("aria-valuetext", "18 s");
    rows.locator("a[href$=task-tests]").hover();
    assertThat(inspector).containsText("Lint");
    assertThat(graph.locator("a[aria-current]")).containsText("Lint");
    page.setViewportSize(360, 780);
    assertThat(session.field("Start")).hasAttribute("aria-valuetext", "6 s");
    Assertions.assertThat(page.evaluate("document.documentElement.scrollWidth <= innerWidth"))
        .isEqualTo(true);
  }

  @BothEngines
  void backRestoresTheLinkFromEachVisitEvenWhenTwoViewsLinkToTheSameTask(Session session) {
    var page = session.open("/build/");
    page.emulateMedia(
        new Page.EmulateMediaOptions()
            .setReducedMotion(ReducedMotion.REDUCE)
            .setForcedColors(ForcedColors.ACTIVE));
    var detail = page.locator("[role=status]");
    assertThat(detail).containsText("Web Image");
    var graph = page.locator(".dependencies a[href$=task-lint]");
    var timeline = page.locator("[role=list] a[href$=task-publish]");
    graph.press("Enter");
    assertThat(detail).containsText("Lint");
    timeline.press("Enter");
    assertThat(detail).containsText("Publish");
    page.goBack();
    assertThat(detail).containsText("Lint");
    assertThat(timeline).isFocused();
    page.goBack();
    assertThat(detail).containsText("Web Image");
    assertThat(graph).isFocused();
    page.goForward();
    assertThat(detail).containsText("Lint");
  }

  @BothEngines
  void picksInSvgSpaceAndKeepsHistorySeparateFromTheWindow(Session session) {
    var page = session.open("/build/");
    var ruler = page.locator("svg[aria-label='Build overview']");
    var inspector = page.locator("[role=status]");
    assertThat(inspector).containsText("Web Image");
    page.emulateMedia(
        new com.microsoft.playwright.Page.EmulateMediaOptions()
            .setReducedMotion(ReducedMotion.REDUCE));
    page.locator(".dependencies a[href$=task-publish]").click();
    assertThat(inspector).containsText("Publish");
    ruler.scrollIntoViewIfNeeded();
    var box = ruler.boundingBox();
    var mouse = page.mouse();
    mouse.click(box.x + box.width * .5, box.y + box.height * .5);
    assertThat(inspector).containsText("Unit tests");
    assertThat(inspector).containsText("9 s of slack");
    page.goBack();
    assertThat(inspector).containsText("Publish");
    ruler.scrollIntoViewIfNeeded();
    box = ruler.boundingBox();
    mouse.move(box.x + box.width * .75, box.y + 5);
    mouse.down();
    mouse.move(box.x + box.width * .25, box.y + 5);
    mouse.up();
    assertThat(session.field("Start")).hasAttribute("aria-valuetext", "18 s");
    assertThat(session.field("End")).hasAttribute("aria-valuetext", "54 s");
    assertThat(inspector).containsText("Publish");
    page.goForward();
    assertThat(inspector).containsText("Unit tests");
    assertThat(session.field("Start")).hasAttribute("aria-valuetext", "18 s");
  }
}
