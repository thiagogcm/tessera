package dev.nthings.tessera.browser;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.ReducedMotion;
import org.assertj.core.api.Assertions;

class MonitorIT {
  @BothEngines
  void staticReportHasTwoGapsAndAReadableTable(Session session) {
    var page = session.open("/monitor/static/");
    assertThat(page.locator("svg[role=img]")).hasCount(2);
    assertThat(page.locator("clipPath")).hasCount(2);
    assertThat(page.locator("linearGradient")).hasCount(2);
    assertThat(page.locator("[data-tessera-bundle]")).hasCount(0);
    page.locator("summary").click();
    var rows = page.locator("tbody tr");
    assertThat(rows).hasCount(58);
    assertThat(rows.first()).containsText("00:59");
    assertThat(rows.last()).containsText("00:00");
    assertThat(page.locator("tbody")).not().containsText("00:16");
    assertThat(page.locator("tbody")).not().containsText("00:17");
    assertThat(page.locator(".inspection")).containsText("Payment authorization");
    page.setViewportSize(320, 780);
    Assertions.assertThat(page.evaluate("document.documentElement.scrollWidth <= innerWidth"))
        .isEqualTo(true);
  }

  @BothEngines
  void bothPlotsUseTheSameCursorAndFreezeOneSnapshot(Session session) {
    var page = session.open("/monitor/");
    session.button("Pause").click();
    var panel = page.locator("[data-through]");
    var latency = page.locator("svg[aria-label='Response time']");
    var rate = page.locator("svg[aria-label='Requests per second']");
    var through = panel.getAttribute("data-through");
    latency.press("Home");
    var start = latency.getAttribute("aria-valuetext");
    latency.press("ArrowRight");
    assertThat(latency).not().hasAttribute("aria-valuetext", start);
    assertThat(rate).hasAttribute("aria-valuetext", latency.getAttribute("aria-valuetext"));
    latency.press("Enter");
    var detail = page.locator(".inspection");
    assertThat(detail).containsText("Pinned");
    var pinned = detail.textContent();
    assertThat(page.locator("svg .pin")).hasCount(2);
    rate.scrollIntoViewIfNeeded();
    var box = rate.boundingBox();
    page.mouse().move(box.x + box.width * .62, box.y + 20);
    page.waitForFunction(
        "() => +document.querySelector('svg[role=slider]').getAttribute('aria-valuenow') > 30");
    assertThat(latency).hasAttribute("aria-valuetext", rate.getAttribute("aria-valuetext"));
    assertThat(detail).containsText(pinned.substring(pinned.indexOf("/")));
    session.button("15 s").click();
    assertThat(latency).hasAttribute("aria-valuemax", "14");
    assertThat(rate).hasAttribute("aria-valuemax", "14");
    session.button("Later").click();
    assertThat(latency).hasAttribute("aria-valuemax", "14");
    assertThat(detail).containsText(pinned.substring(pinned.indexOf("/")));
    session.button("Follow live").click();
    page.waitForFunction(
        "then => +document.querySelector('[data-through]').dataset.through > +then", through);
    assertThat(rate).hasAttribute("aria-valuemax", "59");
    assertThat(detail).containsText(pinned.substring(pinned.indexOf("/")));
    session.button("Clear pin").click();
    assertThat(detail).containsText("Peak p95");
    page.emulateMedia(new Page.EmulateMediaOptions().setReducedMotion(ReducedMotion.REDUCE));
    assertThat(latency.locator("path[pathLength]").first()).hasCSS("animation-name", "none");
    page.setViewportSize(390, 830);
    Assertions.assertThat(page.evaluate("document.documentElement.scrollWidth <= innerWidth"))
        .isEqualTo(true);
  }

  @BothEngines
  void refreshIsOwnedByVisibilityAndTheLiveEffect(Session session) {
    var page = session.page();
    page.addInitScript(
        """
        const start = window.setInterval, stop = window.clearInterval;
        const refreshes = window.refreshes = new Set();
        window.setInterval = (fn,ms,...args) => {
          const id = start(fn,ms,...args);
          if(ms === 1000) refreshes.add(id);
          return id;
        };
        window.clearInterval = id => {refreshes.delete(id);stop(id);};
        """);
    session.open("/monitor/");
    session.button("Pause").waitFor();
    page.waitForFunction("() => refreshes.size === 1");
    var panel = page.locator("[data-through]");
    panel.evaluate("el => el.style.transform='translateY(200vh)'");
    page.waitForFunction("() => !refreshes.size");
    panel.evaluate("el => el.style.removeProperty('transform')");
    page.waitForFunction("() => refreshes.size === 1");
    page.evaluate(
        "() => {Object.defineProperty(document,'hidden',{configurable:true,value:true}); document.dispatchEvent(new Event('visibilitychange'));}");
    page.waitForFunction("() => !refreshes.size");
    page.evaluate(
        "() => {delete document.hidden; document.dispatchEvent(new Event('visibilitychange'));}");
    page.waitForFunction("() => refreshes.size === 1");
    session.button("Pause").click();
    page.waitForFunction("() => !refreshes.size");
  }
}
