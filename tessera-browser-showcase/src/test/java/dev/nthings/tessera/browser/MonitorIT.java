package dev.nthings.tessera.browser;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.ReducedMotion;
import java.util.regex.Pattern;
import org.assertj.core.api.Assertions;

class MonitorIT {
  @BothEngines
  void markerAndLabelsTrackTheSvgInsideARightToLeftDocument(Session session) {
    var page = session.open("/monitor/");
    session.button("Pause").click();
    session.button("Follow live").waitFor();
    var plot = page.locator("svg[aria-label='Response time']");
    plot.press("Home");
    page.waitForFunction(
        "() => +document.querySelector('svg[role=slider]').getAttribute('aria-valuenow') < 4");
    var aligned =
        plot.evaluate(
            """
            svg => {
              document.documentElement.dir = 'rtl';
              svg.style.blockSize = '237px';
              const area = svg.getBoundingClientRect();
              const point = svg.parentElement.querySelector('span').getBoundingClientRect();
              const axis = svg.parentElement.parentElement.lastElementChild;
              const first = axis.firstElementChild.getBoundingClientRect();
              const x = svg.getAttribute('aria-valuenow') / svg.getAttribute('aria-valuemax');
              const value = Number(svg.getAttribute('aria-valuetext').match(/p95 ([0-9]+) ms/)[1]);
              return Math.abs(first.left - area.left) < 1
                && Math.abs(point.left + point.width / 2 - area.left - area.width * x) < 1
                && Math.abs(point.top + point.height / 2 - area.top - area.height * (1 - value / 800)) < 1;
            }
            """);
    Assertions.assertThat(aligned).isEqualTo(true);
  }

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
    session.button("Follow live").waitFor();
    var through = panel.getAttribute("data-through");
    assertThat(page.locator("tbody tr")).hasCount(0);
    page.locator("summary").click();
    assertThat(page.locator("tbody tr")).hasCount(58);
    var ticks = page.locator("tbody th").allTextContents().reversed();
    page.locator("summary").click();
    assertThat(page.locator("tbody tr")).hasCount(0);
    latency.press("Home");
    assertThat(latency)
        .hasAttribute("aria-valuetext", Pattern.compile("^" + ticks.getFirst() + ","));
    latency.press("ArrowRight");
    assertThat(latency).hasAttribute("aria-valuetext", Pattern.compile("^" + ticks.get(1) + ","));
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
    page.mouse().move(0, 0);
    assertThat(rate).hasAttribute("aria-valuetext", Pattern.compile("^" + ticks.get(1) + ","));
    assertThat(latency).hasAttribute("aria-valuetext", rate.getAttribute("aria-valuetext"));
    latency.press("Escape");
    assertThat(rate).hasAttribute("aria-valuetext", Pattern.compile("^" + ticks.getLast() + ","));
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
  void rapidKeysMoveAndPinBeforeTheNextRender(Session session) {
    var page = session.open("/monitor/");
    session.button("Pause").click();
    session.button("Follow live").waitFor();
    page.locator("summary").click();
    assertThat(page.locator("tbody tr")).hasCount(58);
    var third = page.locator("tbody th").allTextContents().reversed().get(2);
    var plots = page.locator("svg[role=slider]");
    plots.first().focus();
    plots
        .first()
        .evaluate(
            """
            el => {
              for (const key of ['Home', 'ArrowRight', 'ArrowRight', 'Enter']) {
                el.dispatchEvent(new KeyboardEvent('keydown', {key, bubbles: true, cancelable: true}));
              }
            }
            """);
    assertThat(page.locator(".inspection")).containsText("Pinned   /   " + third);
    for (var plot : plots.all()) {
      assertThat(plot).hasAttribute("aria-valuetext", Pattern.compile("^" + third + ","));
    }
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
