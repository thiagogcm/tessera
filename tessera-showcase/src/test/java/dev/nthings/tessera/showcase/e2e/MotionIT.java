package dev.nthings.tessera.showcase.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;

@DisplayName("Motion")
class MotionIT {

  /// Animations that move or resize something, as `description: target` lines. Color and opacity
  /// fades are not motion; keyframe animations and transitions of position, size, or transform are.
  private static final String MOVING =
      """
      () => {
        const moving = new RegExp('^(transform|translate|rotate|scale|inset|top|left|right|bottom|'
          + 'width|height|inline-size|block-size|margin|padding|background-position)');
        return document.getAnimations()
          .filter((a) => a.playState === 'running')
          .filter((a) => !(a instanceof CSSTransition) || moving.test(a.transitionProperty))
          .map((a) => (a.transitionProperty ?? a.animationName) + ': '
            + (a.effect?.target?.outerHTML.slice(0, 80) ?? '?') + (a.effect?.pseudoElement ?? ''));
      }
      """;

  /// Tiles on the motion page that animate in as they scroll into view.
  private static final List<String> TILES =
      List.of("Fade in", "Fade up", "Scale in", "Slide in", "Item 1", "Item 8");

  @BrowserTest
  @DisplayName("reduced motion drops the delayed spring and keeps the color feedback")
  void groupFeedback(Session session) {
    session.open("/motion/");
    var label = session.text("notes.md");
    assertThat(label.evaluate("el => getComputedStyle(el).transitionProperty"))
        .isEqualTo("color, translate");
    assertThat(label.evaluate("el => getComputedStyle(el).transitionDelay")).isEqualTo("0s, 0.04s");
    session.reducedMotion();
    session.button("Rename notes.md").focus();
    Session.waitUntil(label, "el => getComputedStyle(el).transitionProperty === 'color'");
    assertThat(label.evaluate("el => getComputedStyle(el).transitionDelay")).isEqualTo("0s");
    assertThat(translate(label)).isEqualTo("6px");
    assertThat(opacity(session.button("Rename notes.md"))).isEqualTo(1);
  }

  @BrowserTest
  @DisplayName("a state without a delay reacts at once, and the resting style waits again")
  void stateDropsTheRestingDelay(Session session) {
    var page = session.open("/fixtures/motion/");
    var button = session.button("Wait to leave");
    var delay = "el => el.getAnimations()[0]?.effect.getTiming().delay";

    button.hover();
    Session.waitUntil(button, "el => el.getAnimations().length === 1");
    assertThat(Session.number(button.evaluate(delay))).as("entering").isZero();
    // Finished, so that leaving starts from the hover style.
    button.evaluate("el => el.getAnimations()[0].finish()");
    page.mouse().move(0, 0);
    Session.waitUntil(button, "el => el.getAnimations().length === 1");
    assertThat(Session.number(button.evaluate(delay))).as("leaving").isEqualTo(5000);
  }

  @BrowserTest
  @DisplayName(
      "a short outgoing fade stays faded, and the chosen blend mode replaces the native one")
  void outgoingSnapshotStaysFaded(Session session) {
    var page = session.open("/fixtures/motion/");
    assertThat(snapshot(page, "", "old", "opacity", 0, 200, 900)).isEqualTo(List.of("1", "0", "0"));
    assertThat(snapshot(page, "", "new", "mixBlendMode", 500)).isEqualTo(List.of("normal"));
  }

  @BrowserTest
  @DisplayName("a delayed incoming snapshot stays hidden until its fade starts")
  void incomingSnapshotWaitsHidden(Session session) {
    var page = session.open("/fixtures/motion/");
    assertThat(snapshot(page, "late", "new", "opacity", 0, 300, 900))
        .isEqualTo(List.of("0", "0", "1"));
  }

  /// The computed `property` of the root's `view` snapshot (`old` or `new`) at each of `times`, in
  /// milliseconds after a view transition starts. An empty `type` starts one without a type.
  private static Object snapshot(
      Page page, String type, String view, String property, Integer... times) {
    return page.evaluate(
        """
        async ({ type, view, property, times }) => {
          const update = () => {};
          const transition = document.startViewTransition(
            type ? { update, types: [type] } : update);
          await transition.ready;
          const animations = document.getAnimations()
            .filter((a) => a.effect.pseudoElement?.startsWith('::view-transition'));
          animations.forEach((a) => a.pause());
          const style = getComputedStyle(
            document.documentElement, `::view-transition-${view}(root)`);
          const values = times.map((time) => {
            animations.forEach((a) => { a.currentTime = time; });
            return style[property];
          });
          transition.skipTransition();
          await transition.finished;
          return values;
        }
        """,
        Map.of("type", type, "view", view, "property", property, "times", List.of(times)));
  }

  @BrowserTest
  @DisplayName("sibling timelines reuse a name independently and rest at full width")
  void scopedScroll(Session session) {
    session.open("/motion/");
    var first = session.role(AriaRole.REGION, "Checkout log");
    var second = session.role(AriaRole.REGION, "Payment log");
    first.scrollIntoViewIfNeeded();
    var seek = "(el,at) => el.scrollLeft=at*(el.scrollWidth-el.clientWidth)";
    first.evaluate(seek, .25);
    second.evaluate(seek, .75);
    assertSibling(first, .25);
    assertSibling(second, .75);
    first.evaluate("el => el.replaceChildren()");
    assertSibling(first, 1);
    assertSibling(second, .75);
    session.reducedMotion();
    assertSibling(second, 1);
  }

  private static void assertSibling(Locator source, double expected) {
    Session.waitUntil(
        source,
        "el => Math.abs(el.nextElementSibling.offsetWidth/el.clientWidth-" + expected + ") < .015");
  }

  @BrowserTest
  @DisplayName("the panel tracks its own middle half in either direction")
  void localScroll(Session session) {
    session.open("/motion/");
    var panel = session.role(AriaRole.REGION, "Chapter preview");
    panel.scrollIntoViewIfNeeded();
    assertProgress(panel, 0.1, 0);
    assertProgress(panel, 0.5, 0.5);
    assertProgress(panel, 0.9, 1);
    assertProgress(panel, 0.375, 0.25);
    session.reducedMotion();
    assertProgress(panel, 0, 1);
  }

  private static void assertProgress(Locator panel, double at, double expected) {
    panel.evaluate("(el, at) => el.scrollTop = at * (el.scrollHeight - el.clientHeight)", at);
    Session.waitUntil(
        panel,
        "el => Math.abs(el.firstElementChild.offsetWidth / el.clientWidth - "
            + expected
            + ") < 0.015");
  }

  @BrowserTest
  @DisplayName("the landing starts at the top of the jump while the fade spans both steps")
  void sequence(Session session) {
    session.open("/motion/");
    var jump = session.button("Lift and land");
    var sample =
        jump.evaluate(
            """
            el => {
              el.focus();
              const animations = el.getAnimations();
              for (const a of animations) {
                a.pause();
                a.currentTime = 300;
              }
              const style = getComputedStyle(el);
              return [animations.length, new DOMMatrix(style.transform).m42, +style.opacity];
            }
            """);
    assertThat(sample).isEqualTo(List.of(3, -12, 0.7));
    session.reducedMotion();
    Session.waitUntil(jump, "el => el.getAnimations().length === 0");
    assertThat(opacity(jump)).isEqualTo(1);
  }

  @BrowserTest
  @DisplayName("with reduced motion, opening and toggling controls moves nothing")
  void reducedMotionMovesNothing(Session session) {
    var page = session.page();
    session.reducedMotion();

    session.open("/overlays/");
    session.button("Open modal").click();
    assertStill(page, "opening a modal");
    page.keyboard().press("Escape");
    session.button("Open start drawer").click();
    assertStill(page, "opening a drawer");
    page.keyboard().press("Escape");

    session.open("/navigation/");
    DisclosureIT.summary(session, "Can several items be open?").click();
    assertStill(page, "switching accordion items");
    session.role(AriaRole.TAB, "HTML").click();
    assertStill(page, "switching tabs");
    var track = session.role(AriaRole.REGION, "Platform highlights");
    track.focus();
    page.keyboard().press("ArrowRight");
    assertStill(page, "scrolling a carousel");

    session.open("/forms/");
    session.role(AriaRole.SWITCH, "Weekly digest").click();
    assertStill(page, "flipping a switch");

    session.open("/motion/");
    var spring = session.text("Bouncy spring");
    spring.scrollIntoViewIfNeeded();
    spring.hover();
    assertStill(page, "hovering a spring tile");
    assertThat(translate(spring)).isEqualTo("0px -12px");

    session.open("/docs/");
    var contents = DisclosureIT.summary(session, "On this page");
    contents.click();
    assertStill(page, "collapsing the table of contents");
    contents.click();
    assertStill(page, "expanding the table of contents");
  }

  @BrowserTest
  @DisplayName("with reduced motion, every tile is visible without scrolling to it")
  void reducedMotionShowsTilesAtOnce(Session session) {
    session.reducedMotion();
    session.open("/motion/");

    for (var tile : tiles(session)) {
      assertThat(opacity(tile)).as(tile.textContent()).isEqualTo(1);
    }
  }

  @BrowserTest
  @DisplayName("tiles that animate in end fully visible once scrolled into view")
  void tilesEndVisible(Session session) {
    session.open("/motion/");

    for (var element : tiles(session)) {
      element.evaluate("el => el.scrollIntoView({ block: 'center' })");
      Session.waitUntil(element, "el => parseFloat(getComputedStyle(el).opacity) > 0.99");
      assertThat(element).isInViewport();
    }
  }

  @BrowserTest
  @DisplayName("hovering a spring tile moves it along the compiled linear() curve")
  void springTileFollowsItsCurve(Session session) {
    var page = session.open("/motion/");
    var tile = session.text("Snappy spring");
    tile.scrollIntoViewIfNeeded();
    // The transition can finish before Playwright returns from hover.
    var completion =
        tile.evaluateHandle(
            """
            el => {
              const state = {};
              el.addEventListener('transitionend', event => {
                if (event.target === el && !event.pseudoElement && event.propertyName === 'translate') {
                  state.curve = getComputedStyle(el).transitionTimingFunction;
                }
              });
              return state;
            }
            """);
    try {
      tile.hover();
      page.waitForFunction("state => !!state.curve", completion);
      assertThat(completion.evaluate("state => state.curve").toString()).startsWith("linear(");
    } finally {
      completion.dispose();
    }
    assertThat(translate(tile)).isEqualTo("0px -12px");
  }

  @BrowserTest
  @DisplayName("hovering a group row or focusing inside it reveals only that row's action")
  void groupStatesRevealTheirRowsAction(Session session) {
    var page = session.open("/motion/");
    var rename = session.button("Rename draft.md");
    var other = session.button("Rename notes.md");
    rename.scrollIntoViewIfNeeded();
    assertThat(opacity(rename)).isZero();

    session.text("draft.md").hover();
    assertThat(opacity(rename)).isEqualTo(1);
    assertThat(opacity(other)).isZero();

    page.mouse().move(0, 0);
    assertThat(opacity(rename)).isZero();
    rename.focus();
    assertThat(opacity(rename)).isEqualTo(1);
    assertThat(opacity(other)).isZero();
  }

  @BrowserTest
  @DisplayName("the reading progress bar fills from the start of the line")
  void progressBarFillsFromTheStart(Session session) {
    var page = session.open("/docs/");
    page.evaluate("scrollTo(0, (document.documentElement.scrollHeight - innerHeight) / 2)");
    page.waitForFunction("() => scrollY > 0");
    var width = Session.DESKTOP_WIDTH;

    var start = Screenshots.meanColor(page, width * 0.05, 0, width * 0.15, 2);
    var end = Screenshots.meanColor(page, width * 0.8, 0, width * 0.15, 2);
    var top = Screenshots.meanColor(page, width * 0.8, 6, width * 0.15, 2);

    assertThat(Screenshots.difference(start, end))
        .as("filled start against empty end")
        .isGreaterThan(40);
    assertThat(Screenshots.difference(end, top)).as("the empty end shows the header").isLessThan(8);
  }

  private static void assertStill(Page page, String action) {
    assertThat((List<?>) page.evaluate(MOVING)).as("moving animations after %s", action).isEmpty();
  }

  private static List<Locator> tiles(Session session) {
    return TILES.stream().flatMap(label -> session.text(label).all().stream()).toList();
  }

  private static String translate(Locator element) {
    return String.valueOf(element.evaluate("el => getComputedStyle(el).translate"));
  }

  private static double opacity(Locator element) {
    return Session.number(element.evaluate("el => parseFloat(getComputedStyle(el).opacity)"));
  }
}
