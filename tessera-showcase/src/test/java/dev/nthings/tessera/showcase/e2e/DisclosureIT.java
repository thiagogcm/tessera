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

  @BrowserTest
  @DisplayName("in right-to-left content, arrow keys follow the visual order")
  void tabsInRightToLeft(Session session) {
    var page = session.open("/fixtures/rtl/");
    var first = tab(session, "First");
    first.focus();

    page.keyboard().press("ArrowLeft");
    assertThat(tab(session, "Second")).isFocused();
    assertThat(session.text("Second stage.")).isVisible();
    page.keyboard().press("ArrowRight");
    assertThat(first).isFocused();
    assertUnderlined(page, first, tab(session, "Second"));
  }

  @BrowserTest
  @DisplayName("each tab bar underlines its own active item")
  void tabBarsUnderlineTheirActiveItem(Session session) {
    var page = session.open("/navigation/");
    var primary = session.role(AriaRole.NAVIGATION, "Primary navigation");
    assertUnderlined(page, Session.link(primary, "Navigation"), Session.link(primary, "Forms"));
    var section = session.role(AriaRole.NAVIGATION, "Section navigation");
    section.scrollIntoViewIfNeeded();
    assertUnderlined(page, Session.link(section, "Navigation"), Session.link(section, "Layout"));

    var java = tab(session, "Java");
    var html = tab(session, "HTML");
    java.scrollIntoViewIfNeeded();
    assertUnderlined(page, java, html);
    html.click();
    Session.waitUntil(
        html, "el => el.closest('[role=tablist]').getAnimations({ subtree: true }).length === 0");
    assertUnderlined(page, html, java);
  }

  @BrowserTest
  @DisplayName("an exclusive accordion opens one item at a time, by click or keyboard")
  void exclusiveAccordion(Session session) {
    var page = session.open("/navigation/");
    var first = session.text("No. Disclosure is native HTML.");
    var second = session.text("Leave out exclusive() for that.");
    assertThat(first).isVisible();
    assertThat(second).isHidden();

    summary(session, "Can several items be open?").click();
    assertThat(second).isVisible();
    assertThat(first).isHidden();

    var question = summary(session, "Does it need JavaScript?");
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

    summary(session, "Does it animate?").click();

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
    var second =
        track.getByRole(AriaRole.HEADING, new Locator.GetByRoleOptions().setName("Scroll markers"));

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
    specials.evaluate("el => el.scrollIntoView({ block: 'center' })");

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
    track.evaluate("el => el.scrollIntoView({ block: 'center' })");
    var box = Session.box(track);
    var previous = scrollButton(track, "inline-start");
    var next = scrollButton(track, "inline-end");

    assertThat(inside(previous, box)).as("previous button on the track").isTrue();
    assertThat(inside(next, box)).as("next button on the track").isTrue();
    assertThat(next[0]).as("next button on the left in right-to-left").isLessThan(previous[0]);
    page.mouse().click(next[0], next[1]);
    Session.waitUntil(track, "el => el.scrollLeft < 0");
    assertThat(track.getByRole(AriaRole.HEADING, new Locator.GetByRoleOptions().setName("Slide 2")))
        .isInViewport();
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

  private static Locator tab(Session session, String name) {
    return session.role(AriaRole.TAB, name);
  }

  static Locator summary(Session session, String question) {
    return session
        .page()
        .locator("summary")
        .filter(new Locator.FilterOptions().setHasText(question));
  }

  /// Fails unless a line is drawn under `active` and not under `other`.
  static void assertUnderlined(Page page, Locator active, Locator other) {
    var under = Screenshots.bottomEdge(page, active);
    var notUnder = Screenshots.bottomEdge(page, other);
    assertThat(Screenshots.difference(under, notUnder))
        .as("line under %s and not under %s", active, other)
        .isGreaterThan(40);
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
