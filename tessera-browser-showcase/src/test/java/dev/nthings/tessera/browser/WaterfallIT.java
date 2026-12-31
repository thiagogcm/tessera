package dev.nthings.tessera.browser;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.microsoft.playwright.Locator;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;

@DisplayName("Trace waterfall")
class WaterfallIT {
  @BothEngines
  @DisplayName("keys and range edits sent before a render build on each other")
  void navigationComposesBeforeTheNextRender(Session session) {
    var page = session.open("/waterfall/");
    session.button("Reset range").waitFor();
    var ruler = page.locator("[aria-label='Trace overview']");
    page.evaluate("document.documentElement.dir = 'rtl'");
    ruler.evaluate(
        """
        el => {
          for (const key of ['=', '=', 'ArrowRight']) {
            el.dispatchEvent(new KeyboardEvent('keydown', {key, bubbles:true, cancelable:true}));
          }
        }
        """);
    assertThat(session.text("Showing 64–104 ms")).isVisible();
    var box = ruler.boundingBox();
    var band = ruler.locator("span").boundingBox();
    assertThat(Math.abs(band.x - box.x - box.width * .4)).isLessThan(1);
    ruler.press("Home");
    assertThat(session.text("Showing 0–160 ms")).isVisible();
    String edit =
        """
        offsets => {
          const fields = document.querySelectorAll('input[type=range]');
          offsets.forEach((value, i) => {
            fields[i].value = value;
            fields[i].dispatchEvent(new Event('input', {bubbles:true}));
          });
        }
        """;
    page.evaluate(edit, List.of(20, 119));
    assertThat(session.text("Showing 20–120 ms")).isVisible();
    // The end offset still refers to 21 ms, even after the start moves to 100.
    page.evaluate(edit, List.of(100, 12));
    assertThat(session.text("Showing 100–101 ms")).isVisible();
  }

  @BothEngines
  @DisplayName("a brushed range applies on release and keeps the selected span described")
  void brushCommitsOnceAndKeepsPinnedContext(Session session) {
    var page = session.open("/waterfall/");
    session.button("Reset range").waitFor();
    page.locator("[role=list] a[href$='detail-bank']").click();
    assertThat(page.locator("nav a[aria-current]")).containsText("Payment");
    var ruler = page.locator("[aria-label='Trace overview']");
    ruler.scrollIntoViewIfNeeded();
    var box = ruler.boundingBox();
    var mouse = page.mouse();
    mouse.move(box.x + box.width * .25, box.y + 8);
    mouse.down();
    mouse.move(box.x - 8, box.y + 8);
    assertThat(ruler.locator(":scope > :last-child")).isVisible();
    assertThat(session.text("Showing 0–160 ms")).isVisible();
    mouse.up();
    assertThat(session.text("Showing 0–40 ms")).isVisible();
    assertThat(page.locator("[role=status]")).containsText("Outside the visible window");
    session.button("Zoom to span").click();
    assertThat(session.text("Showing 60–142 ms")).isVisible();
    session.field("Start").press("ArrowRight");
    assertThat(session.text("Showing 61–142 ms")).isVisible();
    page.setViewportSize(400, 800);
    assertThat(session.text("Showing 61–142 ms")).isVisible();
    session.button("Reset range").click();
    assertThat(session.text("Showing 0–160 ms")).isVisible();
  }

  @BothEngines
  @DisplayName(
      "keys and Alt with the wheel zoom the trace, and Ctrl with the wheel is left to the browser")
  void navigatesTheOverviewWithoutStealingBrowserZoom(Session session) {
    var page = session.open("/waterfall/");
    var ruler = page.locator("[aria-label='Trace overview']");
    ruler.press("=");
    assertThat(session.text("Showing 40–120 ms")).isVisible();
    ruler.press("ArrowRight");
    assertThat(session.text("Showing 48–128 ms")).isVisible();
    assertThat(session.field("Start")).hasAttribute("aria-valuetext", "48 ms");
    ruler.press("Home");
    assertThat(session.text("Showing 0–160 ms")).isVisible();
    String wheel =
        """
        (el, mode) => {
          const rect=el.getBoundingClientRect();
          return el.dispatchEvent(new WheelEvent('wheel', {
            clientX: rect.left+rect.width/2, clientY: rect.top+4,
            deltaY: -2, deltaMode: 2, cancelable:true, ...mode
          }));
        }
        """;
    assertThat(ruler.evaluate(wheel, Map.of("ctrlKey", true))).isEqualTo(true);
    assertThat(ruler.evaluate(wheel, Map.of("altKey", true))).isEqualTo(false);
    assertThat(session.text("Showing 40–120 ms")).isVisible();
  }

  @BothEngines
  @DisplayName("Escape discards the range being brushed")
  void escapeDiscardsThePreview(Session session) {
    var page = session.open("/waterfall/");
    var ruler = page.locator("[aria-label='Trace overview']");
    ruler.scrollIntoViewIfNeeded();
    var box = ruler.boundingBox();
    var mouse = page.mouse();
    mouse.move(box.x + box.width * .25, box.y + 8);
    mouse.down();
    mouse.move(box.x + box.width * .75, box.y + 8);
    var band = ruler.locator(":scope > :last-child");
    assertThat(band).isVisible();
    assertThat(Math.abs(band.boundingBox().width - box.width * .5)).isLessThan(1);
    page.keyboard().press("Escape");
    mouse.up();
    assertThat(band).isHidden();
    assertThat(session.text("Showing 0–160 ms")).isVisible();
  }

  @BothEngines
  @DisplayName("moving focus to another trace cancels the drag and keeps both ranges")
  void changingFocusCancelsADragWithoutMovingEitherWindow(Session session) {
    var page = session.open("/waterfall/compare/");
    var first = page.locator("#first");
    var second = page.locator("#second");
    var ruler = first.locator("[aria-label='Trace overview']");
    second.locator("[aria-label='Trace overview']").waitFor();
    assertThat(first.locator("nav"))
        .hasAttribute("aria-label", "Calls in this trace · first range");
    assertThat(second.locator("nav"))
        .hasAttribute("aria-label", "Calls in this trace · second range");

    first.locator("[role=list] a[href$='detail-bank']").click();
    assertThat(first.locator("[role=status]")).containsText("Bank authorization");
    assertThat(second.locator("[role=status]")).containsText("Nested calls");
    first.getByText("Zoom to span").click();
    assertThat(first).containsText("Showing 60–142 ms");
    assertThat(second).containsText("Showing 0–160 ms");
    ruler.scrollIntoViewIfNeeded();
    var box = ruler.boundingBox();
    var mouse = page.mouse();
    mouse.move(box.x + box.width / 4, box.y + 8);
    mouse.down();
    mouse.move(box.x + box.width / 2, box.y + 8);
    var band = ruler.locator(":scope > :last-child");
    assertThat(band).isVisible();
    second.locator("[aria-label='Trace overview']").focus();
    mouse.up();
    assertThat(band).isHidden();
    assertThat(second).containsText("Showing 0–160 ms");
    assertThat(first).containsText("Showing 60–142 ms");
  }

  @BothEngines
  @DisplayName("without the application, a span leads to its details")
  void staticLinksReachFullDetails(Session session) {
    var page = session.open("/waterfall/static/");
    var bank = page.locator("a").filter(new Locator.FilterOptions().setHasText("Authorize card"));
    assertThat(bank).containsText("82 ms");
    bank.click();
    assertThat(page.locator(":target")).containsText("Bank authorization");
  }

  @BothEngines
  @DisplayName("the selected span and its focus survive startup, reordering and going back")
  void selectionAndFocusSurviveStartupAndReorder(Session session) {
    var images = session.hold("**/*.wasm");
    var page = session.open("/waterfall/");
    var bank = page.locator("[role=list] a[href$='detail-bank']");
    bank.click();
    bank.focus();
    session.release(images);
    assertThat(bank).hasAttribute("aria-current", "true");
    assertThat(bank).isFocused();
    session.button("Longest first").click();
    assertThat(bank).hasAttribute("aria-current", "true");
    assertThat(page.locator("[role=status]")).containsText("Bank authorization");
    page.locator("a[href$='detail-lock']").press("Enter");
    assertThat(page.locator("[role=status]")).containsText("one fifth");
    page.goBack();
    assertThat(page.locator("[role=status]")).containsText("Bank authorization");
  }
}
