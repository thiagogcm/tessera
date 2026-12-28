package dev.nthings.tessera.browser;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.DisplayName;

/// Native events dispatched to Java handlers on the events page.
@DisplayName("Events")
class EventsIT {

  @BothEngines
  @DisplayName("a capture-phase handler can stop a click before it reaches a child")
  void captureHandlersStopClicks(Session session) {
    session.open("/events/");
    session.button("Delete").click();
    session.assertList("Event log", "deleted");

    session.field("Read-only").check();
    session.button("Delete").click();
    session.assertList("Event log", "deleted", "blocked");
  }

  @BothEngines
  @DisplayName("preventing a click's default keeps a checkbox unchecked")
  void preventedDefaultsApply(Session session) {
    session.open("/events/");
    var terms = session.field("Accept terms");
    terms.click();
    session.assertList("Event log", "terms must be read first");
    assertThat(terms).not().isChecked();
  }

  @BothEngines
  @DisplayName("keyboard handlers receive the key and its modifiers")
  void keyboardHandlersReadKeys(Session session) {
    session.open("/events/");
    session.field("Shortcut").press("Shift+A");
    session.assertList("Event log", "Shift+Shift", "Shift+A");
  }

  @BothEngines
  @DisplayName("keyboard handlers can skip the keys of an input method composition")
  void keyboardHandlersSeeCompositions(Session session) {
    session.open("/events/");
    var shortcut = session.field("Shortcut");
    shortcut.dispatchEvent("keydown", Map.of("key", "Enter", "isComposing", true));
    shortcut.press("Enter");
    session.assertList("Event log", "Enter");
  }

  @BothEngines
  void distinguishesPointerAndWheelData(Session session) {
    session.open("/events/");
    var pad = session.page().locator(".input-surface");
    pad.evaluate(
        "el => el.dispatchEvent(new"
            + " PointerEvent('pointerdown',{pointerType:'pen',pointerId:7,buttons:1,pressure:0.5}))");
    pad.evaluate("el => el.dispatchEvent(new PointerEvent('pointercancel',{pointerId:7}))");
    pad.evaluate("el => el.dispatchEvent(new WheelEvent('wheel',{deltaY:-2.5,deltaMode:1}))");
    session.assertList("Event log", "pen 7 1 0.5", "cancel 7", "-2.5 LINE");
  }

  @BothEngines
  void capturedDragUsesLocalSvgUnits(Session session) {
    session.open("/events/");
    var page = session.page();
    var plot = page.locator("svg[aria-label='Pointer coordinates']");
    plot.evaluate("el => el.setAttribute('transform', 'translate(20 10) scale(1.5)')");
    plot.scrollIntoViewIfNeeded();
    var box = plot.boundingBox();
    var mouse = page.mouse();
    mouse.move(box.x + box.width / 2, box.y + box.height / 2);
    mouse.down();
    mouse.move(box.x + box.width + 20, box.y + 10);
    mouse.up();
    session.assertList("Event log", "50,25", "released");
    // Collapse the plot after hit testing, just before the Java handler samples its matrix.
    plot.evaluate(
        "el => el.addEventListener('pointerdown', () => el.setAttribute('transform', 'scale(0)'),"
            + " {capture:true, once:true})");
    mouse.move(box.x + box.width / 2, box.y + box.height / 2);
    mouse.down();
    mouse.up();
    session.assertList("Event log", "50,25", "released", "released");
  }

  @BothEngines
  void latestPreviewPaintsOnceWithoutRendering(Session session) {
    session.open("/events/");
    var plot = session.page().locator("svg[aria-label='Pointer coordinates']");
    assertThat(plot).hasAttribute("data-width", "200");
    var render = plot.getAttribute("data-render");
    plot.evaluate(
        "el => [12,24,36].forEach(clientX => el.dispatchEvent(new"
            + " PointerEvent('pointermove',{clientX})))");
    assertThat(plot).hasCSS("--sample", "36");
    assertThat(plot).hasCSS("--paints", "1");
    assertThat(plot).hasAttribute("data-render", render);
    plot.evaluate(
        "el => {el.dispatchEvent(new PointerEvent('pointermove',{clientX:42}));"
            + " el.dispatchEvent(new PointerEvent('pointerleave'));"
            + " el.setAttribute('width','150')}");
    assertThat(plot).hasAttribute("data-width", "150");
    assertThat(plot).hasCSS("--sample", "");
    assertThat(plot).hasCSS("--paints", "1");
  }

  @Chromium
  @DisplayName("a one-shot listener fires once until a render binds it again")
  void oneShotListenersFireOnce(Session session) {
    session.open("/events/");
    session.button("Claim reward").click();
    var claimed = session.button("Reward claimed");
    claimed.click();
    claimed.click();
    session.assertList("Event log", "reward 1");

    session.button("Offer another reward").click();
    session.button("Claim reward").click();
    claimed.click();
    session.assertList("Event log", "reward 1", "reward 2");
  }
}
