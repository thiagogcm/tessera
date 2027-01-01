package dev.nthings.tessera.showcase.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.BoundingBox;
import com.microsoft.playwright.options.ReducedMotion;
import java.util.List;
import org.junit.jupiter.api.DisplayName;

@DisplayName("Tabs, accordions and carousels")
class DisclosureIT {

  @BrowserTest
  @DisplayName("custom summary content keeps native disclosure and the supplied name")
  void summarySlot(Session session) {
    session.open("/navigation/");
    var summary = session.page().locator("summary[aria-label='Keyboard controls']");
    assertThat(summary).hasAccessibleName("Keyboard controls");
    var answer = session.text("Press Enter or Space to open and close this section.");
    assertThat(answer).isHidden();
    summary.press("Enter");
    assertThat(answer).isVisible();
    assertThat(summary).hasCSS("font-weight", "700");
    summary.press("Space");
    assertThat(answer).isHidden();
  }

  @BrowserTest
  @DisplayName("scoped tab styles follow keyboard selection and stop at nested components")
  void compactTabs(Session session) {
    var page = session.open("/fixtures/compact/");
    var first = tab(session, "Init");
    assertThat(first).hasCSS("font-size", "17px");
    assertThat(first).hasCSS("font-weight", "800");
    assertThat(session.role(AriaRole.TABPANEL, "Init")).hasCSS("padding-top", "3px");
    assertThat(page.locator(".code-line")).hasCSS("padding-left", "9px");
    var icon = tab(session, "More").locator(".tab-icon");
    assertThat(icon).hasCSS("opacity", "0.5");
    first.press("ArrowRight");
    assertThat(icon).hasCSS("opacity", "1");
    assertThat(tab(session, "More")).hasCSS("font-weight", "800");
    assertThat(first).hasCSS("font-weight", "500");
    first.click();
    assertThat(icon).hasCSS("opacity", "0.5");
    tab(session, "More").locator("svg").click();
    assertThat(tab(session, "Read")).not().hasCSS("font-size", "17px");
    assertThat(session.role(AriaRole.TABPANEL, "Read")).not().hasCSS("padding-top", "3px");
  }

  @BrowserTest
  @DisplayName("a collapsed outline opens with the keyboard and an icon alone enables search")
  void compactNavigation(Session session) {
    var page = session.open("/fixtures/compact/");
    var outline = session.role(AriaRole.NAVIGATION, "Contents");
    var link = Session.link(outline, "Setup");
    assertThat(link).isHidden();
    var summary = outline.locator("summary");
    assertThat(summary).hasCSS("font-size", "17px");
    assertThat(summary.locator("svg")).hasCSS("opacity", "0.5");
    summary.press("Enter");
    assertThat(link).isVisible();
    assertThat(link).hasCSS("font-size", "15px");
    if ((Boolean) page.evaluate("CSS.supports('selector(:target-current)')")) {
      assertThat(link).hasCSS("font-weight", "800");
    }
    assertThat(summary.locator("svg")).hasCSS("opacity", "1");
    page.keyboard().press("Control+K");
    assertThat(page.getByRole(AriaRole.SEARCHBOX)).isFocused();
  }

  @BrowserTest
  @DisplayName("content tabs switch panels by click and keyboard, with one tab stop")
  void contentTabs(Session session) {
    var page = session.open("/navigation/");
    var java = tab(session, "Java");
    var html = tab(session, "HTML");
    var javaPanel = session.text("Components are plain Java records and builders.");
    var htmlPanel = session.text("Output is semantic, validated HTML.");
    assertThat(javaPanel).isVisible();
    assertThat(htmlPanel).isHidden();

    html.click();
    assertThat(page.getByRole(AriaRole.TAB, new Page.GetByRoleOptions().setSelected(true)))
        .hasText("HTML");
    assertThat(htmlPanel).isVisible();
    assertThat(javaPanel).isHidden();

    page.keyboard().press("ArrowLeft");
    assertThat(java).isFocused();
    assertThat(javaPanel).isVisible();
    page.keyboard().press("End");
    assertThat(tab(session, "CSS")).isFocused();
    assertThat(session.text("Shared styles load before the CSS for this route.")).isVisible();
    page.keyboard().press("Home");
    assertThat(java).isFocused();

    page.keyboard().press("Tab");
    assertThat(session.role(AriaRole.TABPANEL, "Java")).isFocused();
    page.keyboard().press("Shift+Tab");
    assertThat(java).isFocused();
  }

  @BrowserTest(cases = "closedPanelLinks")
  @DisplayName("a link into a closed tab selects it, on arrival and within the page")
  void linkOpensClosedTab(Session session, String fragment) {
    var page = session.open("/navigation/" + fragment);
    var java = tab(session, "Java");
    var html = tab(session, "HTML");
    var panel = session.role(AriaRole.TABPANEL, "HTML");
    assertThat(html).hasAttribute("aria-selected", "true");
    assertThat(panel).isInViewport();
    assertThat(session.text("Components are plain Java records and builders.")).isHidden();

    java.click();
    page.evaluate("scrollTo(0, 0)");
    page.evaluate("fragment => { location.hash = ''; location.hash = fragment; }", fragment);
    assertThat(html).hasAttribute("aria-selected", "true");
    assertThat(java).hasAttribute("tabindex", "-1");
    assertThat(panel).isInViewport();
  }

  static List<String> closedPanelLinks() {
    return List.of("#examples--demo-tabs--panel-html", "#:~:text=Output%20is%20semantic");
  }

  @BrowserTest
  @DisplayName("in right-to-left content, arrow keys follow the visual order")
  void tabsInRightToLeft(Session session) {
    var page = session.reducedMotion().open("/fixtures/rtl/");
    var first = tab(session, "First");
    first.focus();

    page.keyboard().press("ArrowLeft");
    assertThat(tab(session, "Second")).isFocused();
    assertThat(session.text("Second stage.")).isVisible();
    page.keyboard().press("ArrowRight");
    assertThat(first).isFocused();
    Screenshots.assertUnderlined(page, first, tab(session, "Second"));
  }

  @BrowserTest
  @DisplayName("each tab bar underlines its own active item")
  void tabBarsUnderlineTheirActiveItem(Session session) {
    var page = session.reducedMotion().open("/navigation/");
    var primary = session.role(AriaRole.NAVIGATION, "Primary navigation");
    Screenshots.assertUnderlined(
        page, Session.link(primary, "Navigation"), Session.link(primary, "Forms"));
    var section = session.role(AriaRole.NAVIGATION, "Section navigation");
    section.scrollIntoViewIfNeeded();
    Screenshots.assertUnderlined(
        page, Session.link(section, "Navigation"), Session.link(section, "Layout"));

    var java = tab(session, "Java");
    var html = tab(session, "HTML");
    java.scrollIntoViewIfNeeded();
    Screenshots.assertUnderlined(page, java, html);
    html.click();
    Screenshots.assertUnderlined(page, html, java);
  }

  @BrowserTest
  @DisplayName("an exclusive accordion opens one item at a time, by click or keyboard")
  void exclusiveAccordion(Session session) {
    var page = session.open("/navigation/");
    var first = session.text("No. Disclosure is native HTML.");
    var second = session.text("Leave out exclusive() for that.");
    assertThat(first).isVisible();
    assertThat(second).isHidden();

    session.summary("Can several items be open?").click();
    assertThat(second).isVisible();
    assertThat(first).isHidden();

    var question = session.summary("Does it need JavaScript?");
    question.focus();
    page.keyboard().press("Enter");
    assertThat(first).isVisible();
    assertThat(second).isHidden();
    page.keyboard().press("Enter");
    assertThat(first).isHidden();
  }

  @BrowserTest
  @DisplayName("two FAQs built with the same id stay independent")
  void accordionsWithTheSameIdStayIndependent(Session session) {
    session.open("/navigation/");
    var gettingStarted = session.text("No. Disclosure is native HTML.");
    var styling = session.text("Yes, through the design tokens.");
    assertThat(gettingStarted).isVisible();
    assertThat(styling).isVisible();

    session.summary("Does it animate?").click();

    assertThat(session.text("Only when motion is allowed.")).isVisible();
    assertThat(styling).isHidden();
    assertThat(gettingStarted).isVisible();
  }

  @BrowserTest
  @DisplayName("on a phone, a carousel scrolls to the next slide from the keyboard")
  void carouselScrollsFromKeyboard(Session session) {
    var page = session.width(Session.PHONE_WIDTH).open("/navigation/");
    var track = session.role(AriaRole.REGION, "Platform highlights");
    track.scrollIntoViewIfNeeded();
    var second = Session.role(track, AriaRole.HEADING, "Scroll markers");

    track.focus();
    page.keyboard().press("ArrowRight");

    Session.waitUntil(track, "el => el.scrollLeft > 0");
    assertThat(second).isInViewport();
  }

  @BrowserTest(Engine.CHROMIUM)
  @DisplayName("each carousel's previous and next buttons scroll only their own track")
  void carouselButtonsScrollTheirOwnTrack(Session session) {
    var page = session.open("/navigation/");
    var platform = session.role(AriaRole.REGION, "Platform highlights");
    var specials = session.role(AriaRole.REGION, "Café specials");
    Session.center(specials);

    for (var track : List.of(specials, platform)) {
      var next = scrollButton(track, "inline-end");
      assertThat(inside(next, Session.box(track))).as("next button on its track").isTrue();
      page.mouse().click(next[0], next[1]);
      Session.waitUntil(track, "el => el.scrollLeft > 0");
    }
    var previous = scrollButton(specials, "inline-start");
    page.mouse().click(previous[0], previous[1]);
    Session.waitUntil(specials, "el => el.scrollLeft === 0");
    assertThat(Session.number(platform.evaluate("el => el.scrollLeft")))
        .as("the other track")
        .isPositive();
  }

  @BrowserTest(Engine.CHROMIUM)
  @DisplayName("in right-to-left content, carousel buttons sit on the track and scroll it")
  void carouselButtonsInRightToLeft(Session session) {
    var page = session.open("/fixtures/rtl/");
    var track = session.role(AriaRole.REGION, "Highlights");
    Session.center(track);
    var box = Session.box(track);
    var previous = scrollButton(track, "inline-start");
    var next = scrollButton(track, "inline-end");

    assertThat(inside(previous, box)).as("previous button on the track").isTrue();
    assertThat(inside(next, box)).as("next button on the track").isTrue();
    assertThat(next[0]).as("next button on the left in right-to-left").isLessThan(previous[0]);
    page.mouse().click(next[0], next[1]);
    Session.waitUntil(track, "el => el.scrollLeft < 0");
    assertThat(Session.role(track, AriaRole.HEADING, "Slide 2")).isInViewport();
  }

  @BrowserTest
  @DisplayName("buttons outside a carousel scroll it, smoothly unless motion is reduced")
  void externalCarouselButtons(Session session) {
    var page = session.reducedMotion().width(Session.PHONE_WIDTH).open("/fixtures/carousel/");
    var track = session.role(AriaRole.REGION, "Results");
    var previous = session.button("Previous slide");
    var next = session.button("Next slide");
    assertThat(previous).isDisabled();
    // With reduced motion the track has moved by the time the click returns.
    assertThat(Session.number(page.evaluate(CLICK_AND_READ, "Next slide"))).isPositive();
    assertThat(previous).isEnabled();
    assertThat(Session.number(page.evaluate(CLICK_AND_READ, "Previous slide"))).isZero();
    assertThat(previous).isDisabled();

    page.emulateMedia(new Page.EmulateMediaOptions().setReducedMotion(ReducedMotion.NO_PREFERENCE));
    assertThat(Session.number(page.evaluate(CLICK_AND_READ, "Next slide"))).isZero();
    Session.waitUntil(track, "el => el.scrollLeft > 100");
    assertThat(next).isEnabled();
  }

  /// Clicks the button of the given name and returns the scroll offset of the track right after.
  private static final String CLICK_AND_READ =
      """
      name => {
        document.querySelector(`button[aria-label="${name}"]`).click();
        return document.querySelector('[role=region]').scrollLeft;
      }
      """;

  @BrowserTest
  @DisplayName("manual tabs move focus past a disabled tab and switch only on Enter")
  void manualTabs(Session session) {
    var page = session.open("/fixtures/controls/");
    var lisbon = tab(session, "Lisbon");
    var quito = tab(session, "Quito");
    lisbon.focus();

    page.keyboard().press("ArrowRight");
    assertThat(quito).isFocused();
    assertThat(session.text("Lisbon is healthy.")).isVisible();
    // Leaving without choosing puts the tab stop back on the selected tab.
    page.keyboard().press("Tab");
    page.keyboard().press("Shift+Tab");
    assertThat(lisbon).isFocused();

    page.keyboard().press("End");
    page.keyboard().press("Enter");
    assertThat(session.text("Quito is degraded.")).isVisible();
    assertThat(session.text("Lisbon is healthy.")).isHidden();
    page.keyboard().press("ArrowRight");
    assertThat(lisbon).isFocused();
    tab(session, "Oslo").click(new Locator.ClickOptions().setForce(true));
    assertThat(session.text("Quito is degraded.")).isVisible();
  }

  @BrowserTest(cases = "directions")
  @DisplayName("buttons outside a carousel reach every slide and stop at both ends")
  void externalButtonsReachEverySlide(Session session, String direction) {
    session.reducedMotion().open("/fixtures/controls/");
    var track = session.role(AriaRole.REGION, "Photos " + direction);
    var frame = track.locator("..");
    var previous = Session.role(frame, AriaRole.BUTTON, "Previous slide");
    var next = Session.role(frame, AriaRole.BUTTON, "Next slide");
    var last = Session.role(track, AriaRole.HEADING, "Photo 5");
    session.width(Session.PHONE_WIDTH);
    assertThat(previous).isDisabled();

    for (var slide = 2; slide <= 5; slide++) {
      next.click();
      assertThat(Session.role(track, AriaRole.HEADING, "Photo " + slide)).isInViewport();
    }
    assertThat(next).isDisabled();
    assertThat(last).isInViewport();

    previous.click();
    assertThat(next).isEnabled();
    assertThat(last).not().isInViewport();
  }

  static List<String> directions() {
    return List.of("ltr", "rtl");
  }

  private static Locator tab(Session session, String name) {
    return session.role(AriaRole.TAB, name);
  }

  /// The window coordinates of the centre of the carousel's `::scroll-button(<direction>)`.
  private static double[] scrollButton(Locator track, String direction) {
    var center =
        (List<?>)
            track.evaluate(
                """
                (el, direction) => {
                  const s = getComputedStyle(el, `::scroll-button(${direction})`);
                  // Offsets are from the padding box of the nearest positioned ancestor, or from
                  // the document when there is none.
                  let block = el.parentElement;
                  while (block && getComputedStyle(block).position === 'static') {
                    block = block.parentElement;
                  }
                  const box = block?.getBoundingClientRect();
                  const x = block ? box.left + block.clientLeft : -scrollX;
                  const y = block ? box.top + block.clientTop : -scrollY;
                  // The laid-out box, moved by its translate: "<x> <y>", each in px or %.
                  const width = parseFloat(s.width), height = parseFloat(s.height);
                  const shift = (value, size) =>
                    value?.endsWith('%') ? (parseFloat(value) / 100) * size : parseFloat(value) || 0;
                  const [tx, ty] = s.translate === 'none' ? [] : s.translate.split(' ');
                  return [
                    x + parseFloat(s.left) + width / 2 + shift(tx, width),
                    y + parseFloat(s.top) + height / 2 + shift(ty, height),
                  ];
                }
                """,
                direction);
    return new double[] {Session.number(center.get(0)), Session.number(center.get(1))};
  }

  private static boolean inside(double[] point, BoundingBox box) {
    return point[0] > box.x
        && point[0] < box.x + box.width
        && point[1] > box.y
        && point[1] < box.y + box.height;
  }
}
