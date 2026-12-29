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
    page.locator("summary").click();
    var first = page.locator("tbody tr").last();
    assertThat(first).isVisible();
    var median = first.locator("td").nth(1).textContent();
    var p95 = first.locator("td").nth(2).textContent();
    plot.press("Home");
    page.waitForFunction(
        "() => +document.querySelector('svg[role=slider]').getAttribute('aria-valuenow') < 4");
    assertThat(session.text("p50 " + median + " ms")).isVisible();
    assertThat(session.text("p95 " + p95 + " ms")).isVisible();
    var aligned =
        plot.evaluate(
            """
            (svg, values) => {
              document.documentElement.dir = 'rtl';
              svg.style.blockSize = '237px';
              const area = svg.getBoundingClientRect();
              const points = Array.from(svg.parentElement.querySelectorAll('span'),
                  node => node.getBoundingClientRect());
              const axis = svg.parentElement.parentElement.lastElementChild;
              const first = axis.firstElementChild.getBoundingClientRect();
              const x = svg.getAttribute('aria-valuenow') / svg.getAttribute('aria-valuemax');
              return Math.abs(first.left - area.left) < 1 && values.every(value =>
                points.some(point => Math.abs(point.left + point.width / 2 - area.left - area.width * x) < 1
                  && Math.abs(point.top + point.height / 2 - area.top - area.height * (1 - value / 800)) < 1));
            }
            """,
            java.util.List.of(median, p95));
    Assertions.assertThat(aligned).isEqualTo(true);
  }

  @BothEngines
  void staticReportHasTwoGapsAndAReadableTable(Session session) {
    var page = session.open("/monitor/static/");
    assertThat(session.role(com.microsoft.playwright.options.AriaRole.IMG, "Response time"))
        .isVisible();
    assertThat(session.role(com.microsoft.playwright.options.AriaRole.IMG, "Requests per second"))
        .isVisible();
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
    var latency = page.locator("svg[aria-label='Response time']");
    var rate = page.locator("svg[aria-label='Requests per second']");
    session.button("Follow live").waitFor();
    var latest = latency.getAttribute("aria-valuetext");
    assertThat(page.locator("tbody tr")).hasCount(0);
    page.locator("summary").click();
    assertThat(page.locator("tbody tr").first()).isVisible();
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
    assertThat(latency).not().hasAttribute("aria-valuetext", latest);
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
  void oneBrushedIntervalFiltersBothPlotsTotalsAndRowsAndCanRevealAPin(Session session) {
    var page = session.open("/monitor/");
    session.button("Pause").click();
    session.button("Follow live").waitFor();
    page.locator("summary").click();
    var rows = page.locator("tbody tr");
    assertThat(rows).hasCount(58);
    var all = rows.allInnerTexts();
    var latency = page.locator("svg[aria-label='Response time']");
    var traffic = page.locator("svg[aria-label='Requests per second']");
    var ruler = page.locator("svg[aria-label='Latency overview']");
    var start = session.field("Start");
    var end = session.field("End");
    var domainStart = second(start.getAttribute("aria-valuetext"));
    var expected =
        all.stream()
            .filter(row -> {
              int t = second(row.split("\\s+")[0]) - domainStart;
              return t >= 20 && t <= 40;
            })
            .toList();
    latency.press("Home");
    latency.press("Enter");
    assertThat(page.locator(".inspection")).containsText("Pinned");
    ruler.scrollIntoViewIfNeeded();
    var box = ruler.boundingBox();
    var mouse = page.mouse();
    for (boolean cancel : new boolean[] {true, false}) {
      mouse.move(box.x + box.width * 40 / 59, box.y + 12);
      mouse.down();
      mouse.move(box.x + box.width * 20 / 59, box.y + 12);
      assertThat(rows).hasCount(58);
      if (cancel) {
        page.keyboard().press("Escape");
      }
      mouse.up();
    }
    assertThat(rows).hasCount(expected.size());
    Assertions.assertThat(rows.allInnerTexts()).isEqualTo(expected);
    assertThat(latency).hasAttribute("aria-valuemax", "20");
    assertThat(traffic).hasAttribute("aria-valuemax", "20");
    var totals = session.role(com.microsoft.playwright.options.AriaRole.GROUP, "Selected interval");
    int requests = 0;
    int errors = 0;
    for (var row : expected) {
      var cells = row.split("\\s+");
      requests += Integer.parseInt(cells[1]);
      errors += Integer.parseInt(cells[4]);
    }
    assertThat(totals).containsText(requests + " requests · " + errors + " error");
    assertThat(page.locator(".inspection")).containsText("outside this window");
    session.button("Reveal pin").click();
    assertThat(start).hasValue("0");
    assertThat(latency).hasAttribute("aria-valuemax", "20");
    assertThat(page.locator(".inspection")).not().containsText("outside");
    start.press("ArrowRight");
    end.press("ArrowLeft");
    assertThat(traffic).hasAttribute("aria-valuemax", "18");
    ruler.press("Home");
    assertThat(rows).hasCount(58);
    assertThat(latency).hasAttribute("aria-valuemax", "59");
    assertThat(session.button("Follow live")).isVisible();
    session.button("Follow live").click();
    assertThat(session.button("Pause")).isVisible();
    assertThat(page.locator(".inspection")).containsText("Pinned");
  }

  @BothEngines
  void selectingOnlyMissingReportsKeepsControlsAndDoesNotInventIdleTraffic(Session session) {
    var page = session.open("/monitor/");
    session.button("Pause").click();
    session.button("Follow live").waitFor();
    var start = session.field("Start");
    var end = session.field("End");
    int gap = Math.floorMod(16 - second(start.getAttribute("aria-valuetext")), 60);
    start.fill(Integer.toString(gap));
    assertThat(end).hasAttribute("max", Integer.toString(58 - gap));
    end.fill("0");
    assertThat(session.text("No reports in this interval")).isVisible();
    var totals = session.role(com.microsoft.playwright.options.AriaRole.GROUP, "Selected interval");
    assertThat(totals).containsText("0 of 2 seconds reported");
    assertThat(totals).not().containsText("requests");
    assertThat(session.button("Pin peak")).hasCount(0);
    page.locator("summary").click();
    assertThat(page.locator("tbody tr")).hasCount(0);
    end.press("ArrowRight");
    assertThat(page.locator("tbody tr")).hasCount(1);
    assertThat(session.button("Pin peak")).isVisible();
  }

  private static int second(String clock) {
    var parts = clock.split(":");
    return 60 * Integer.parseInt(parts[0]) + Integer.parseInt(parts[1]);
  }

  @BothEngines
  void rapidKeysMoveAndPinBeforeTheNextRender(Session session) {
    var page = session.open("/monitor/");
    session.button("Pause").click();
    session.button("Follow live").waitFor();
    page.locator("summary").click();
    assertThat(page.locator("tbody tr").first()).isVisible();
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
}
