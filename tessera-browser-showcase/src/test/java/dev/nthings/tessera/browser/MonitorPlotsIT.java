package dev.nthings.tessera.browser;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.ForcedColors;
import com.microsoft.playwright.options.ReducedMotion;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;
import org.assertj.core.api.Assertions;

/// The plots of the monitor share one reading and stay readable at any size.
class MonitorPlotsIT {
  @BothEngines
  void bothPlotsUseTheSameCursorAndFreezeOneSnapshot(Session session) {
    var page = Monitor.openPaused(session);
    var latency = page.locator("svg[aria-label='Response time']");
    var rate = page.locator("svg[aria-label='Requests per second']");
    var latest = latency.getAttribute("aria-valuetext");
    assertThat(page.locator("details tbody tr")).hasCount(0);
    page.locator("summary").click();
    assertThat(page.locator("details tbody tr").first()).isVisible();
    var ticks = page.locator("details tbody th").allTextContents().reversed();
    page.locator("summary").click();
    assertThat(page.locator("details tbody tr")).hasCount(0);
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
    rate.scrollIntoViewIfNeeded();
    var box = rate.boundingBox();
    page.mouse().move(box.x + box.width * .62, box.y + 20);
    var reading = page.getByText(Pattern.compile("^SAMPLE\\s+"));
    assertThat(reading).not().containsText(ticks.get(1));
    assertThat(latency).hasAttribute("aria-valuetext", Pattern.compile("^" + ticks.get(1) + ","));
    page.keyboard().press("Enter");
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
    session.assertNoSidewaysScroll();
  }

  @BothEngines
  void aKeyboardReadingStaysAtTheSameSecondAcrossPlotsAndLayoutChanges(Session session) {
    var page = session.open("/monitor/");
    session.button("Compare spike").press("Enter");
    var latency = session.role(AriaRole.SLIDER, "Response time");
    var traffic = session.role(AriaRole.SLIDER, "Requests per second");
    var heat = session.role(AriaRole.SLIDER, "Requests by second and latency");
    var hint = page.getByRole(AriaRole.TOOLTIP);
    assertThat(session.field("Start")).hasAttribute("aria-valuetext", "00:33");
    latency.evaluate("plot => plot.scrollIntoView({block:'center'})");
    latency.press("Home");
    for (int i = 0; i < 3; i++) {
      page.keyboard().press("ArrowRight");
    }
    assertThat(hint).containsText("00:36");
    checkHint(latency, .3);
    page.evaluate("scrollBy(0, 80)");
    checkHint(latency, .3);
    page.keyboard().press("Tab");
    assertThat(traffic).isFocused();
    assertThat(traffic)
        .hasAttribute("aria-valuetext", Pattern.compile("00:36, .*Checkout rollout"));
    page.keyboard().press("ArrowRight");
    page.keyboard().press("Tab");
    assertThat(heat).isFocused();
    assertThat(heat).hasAttribute("aria-valuetext", Pattern.compile("^00:37,"));
    page.keyboard().press("ArrowRight");
    page.keyboard().press("Enter");
    assertThat(page.locator(".inspection")).containsText("Pinned   /   00:38");
    page.emulateMedia(
        new Page.EmulateMediaOptions()
            .setForcedColors(ForcedColors.ACTIVE)
            .setReducedMotion(ReducedMotion.REDUCE));
    page.evaluate("document.documentElement.style.fontSize='200%'");
    page.setViewportSize(390, 830);
    heat.evaluate("plot => plot.scrollIntoView({block:'center'})");
    assertThat(hint).containsText("00:38");
    checkHint(heat, .5);
    session.assertNoSidewaysScroll();
    page.keyboard().press("Escape");
    assertThat(hint).isHidden();
    assertThat(heat).isFocused();
    assertThat(latency).hasAttribute("aria-valuetext", Pattern.compile("^00:43,"));
    assertThat(page.locator(".inspection")).containsText("Pinned   /   00:38");
  }

  @BothEngines
  void rapidKeysMoveAndPinBeforeTheNextRender(Session session) {
    var page = Monitor.openPaused(session);
    page.locator("summary").click();
    assertThat(page.locator("details tbody tr").first()).isVisible();
    var third = page.locator("details tbody th").allTextContents().reversed().get(2);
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
  void inspectingAHeatmapColumnUpdatesBothPlotsAndReportsTheActualBucketCounts(Session session) {
    var page = Monitor.openPaused(session);
    page.locator("summary").click();
    var rows = page.locator("details tbody tr");
    assertThat(rows).hasCount(58);
    var latest = rows.first().innerText().split("\\s+");
    var history = session.role(AriaRole.REGION, "Sample history");
    var offset = history.evaluate("el => { el.scrollTop = 180; return el.scrollTop }");
    Assertions.assertThat(((Number) offset).intValue()).isPositive();
    var heat = session.role(AriaRole.SLIDER, "Requests by second and latency");
    heat.press("Home");
    var latency = session.role(AriaRole.SLIDER, "Response time");
    var first = rows.last().locator("th").textContent();
    assertThat(latency).hasAttribute("aria-valuetext", Pattern.compile("^" + first + ","));
    heat.press("End");
    var traffic = session.role(AriaRole.SLIDER, "Requests per second");
    assertThat(traffic).hasAttribute("aria-valuetext", Pattern.compile("^" + latest[0] + ","));
    assertThat(heat)
        .hasAttribute("aria-valuetext", Pattern.compile("<100 ms, " + latest[6] + " requests"));
    var counts = session.role(AriaRole.GROUP, "Requests at " + latest[0]).locator("dd");
    assertThat(counts.last()).hasText(latest[6]);
    assertThat(counts.first()).hasText(latest[6 + counts.count() - 1]);
    assertThat(heat).isFocused();
    Assertions.assertThat(history.evaluate("el => el.scrollTop")).isEqualTo(offset);
    heat.press("Enter");
    assertThat(page.locator(".inspection")).containsText("Pinned   /   " + latest[0]);
  }

  @BothEngines
  void movingFromTheHeatmapToTheCountKeepsTheSelectedRequests(Session session) {
    var page = Monitor.openSpike(session);
    var plot = session.role(AriaRole.SLIDER, "Requests by second and latency");
    plot.evaluate("el => el.scrollIntoView({block:'center'})");
    var box = Objects.requireNonNull(plot.boundingBox());
    page.mouse().click(box.x + box.width / 2, box.y + 11);
    var count = session.button("Inspect ≥700 ms at 00:38, 4 requests");
    count.hover();
    count.click();
    assertThat(session.role(AriaRole.COMBOBOX, "Checkout, slowest first").locator("option"))
        .hasCount(4);
    assertThat(session.role(AriaRole.DIALOG, "Checkout details")).containsText("C38-108");
    page.keyboard().press("Escape");
    assertThat(count).isFocused();
  }

  @BothEngines
  void tappingASecondCommitsWithoutHover(Session session) {
    var browser = session.page().context().browser();
    try (var page = browser.newPage(new Browser.NewPageOptions().setHasTouch(true))) {
      page.navigate(session.url("/monitor/"));
      page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Compare spike")).tap();
      assertThat(page.getByLabel("Start", new Page.GetByLabelOptions().setExact(true)))
          .hasAttribute("aria-valuetext", "00:33");
      var heat =
          page.getByRole(
              AriaRole.SLIDER,
              new Page.GetByRoleOptions().setName("Requests by second and latency"));
      heat.tap();
      page.getByRole(
              AriaRole.BUTTON,
              new Page.GetByRoleOptions().setName("Inspect ≥700 ms at 00:38, 4 requests"))
          .tap();
      assertThat(page.getByRole(AriaRole.DIALOG)).containsText("C38-108");
    }
  }

  @BothEngines
  void clickingAGapClearsThePreviewAndAnExpiredPinKeepsItsOriginalReading(Session session) {
    var page = Monitor.openPaused(session);
    var heat = session.role(AriaRole.SLIDER, "Requests by second and latency");
    var from = Monitor.second(session.field("Start").getAttribute("aria-valuetext"));
    int gap = Math.floorMod(16 - from, 60);
    var latest = heat.getAttribute("aria-valuenow");
    int reported = gap > 4 ? gap - 2 : gap + 4;
    heat.scrollIntoViewIfNeeded();
    var box = heat.boundingBox();
    page.mouse().move(box.x + box.width * reported / 59, box.y + 20);
    var preview = page.getByText(Pattern.compile("^SAMPLE\\s+"));
    var original = session.field("End").getAttribute("aria-valuetext");
    assertThat(preview).not().containsText(original);
    page.mouse().click(box.x + Math.clamp(box.width * gap / 59, 1, box.width - 1), box.y + 20);
    assertThat(preview).containsText(original);
    assertThat(heat).hasAttribute("aria-valuenow", latest);
    assertThat(session.button("Pin peak")).isVisible();

    heat.press("Home");
    heat.press("Enter");
    var detail = page.locator(".inspection");
    assertThat(detail).containsText("Pinned");
    var reading = detail.textContent().split("/", 2)[1];
    session.button("Follow live").click();
    assertThat(detail).containsText("outside retained history");
    assertThat(detail).containsText(reading);
    assertThat(session.button("Reveal pin")).hasCount(0);
  }

  @BothEngines
  void readingFromTheOldestSampleSurvivesNewReportsUntilFollowLive(Session session) {
    var page = session.page();
    page.clock().install();
    session.open("/monitor/");
    var plot = session.role(AriaRole.SLIDER, "Requests per second");
    plot.press("End");
    assertThat(session.button("Follow live")).isVisible();
    plot.press("Home");
    page.clock().runFor(3500);
    // Even if both missing seconds are at the beginning, the first report is within two ticks.
    assertThat(plot).hasAttribute("aria-valuenow", Pattern.compile("^[012]$"));
    var first = plot.getAttribute("aria-valuetext");
    plot.press("ArrowRight");
    assertThat(plot).not().hasAttribute("aria-valuetext", first);
    var next = plot.getAttribute("aria-valuetext").split(",")[0];
    page.clock().runFor(3500);
    plot.press("Enter");
    assertThat(page.locator(".inspection")).containsText("Pinned   /   " + next);
    session.button("Follow live").click();
    assertThat(page.locator(".inspection")).containsText("outside retained history");
  }

  @BothEngines
  void markerAndLabelsTrackTheSvgInsideARightToLeftDocument(Session session) {
    var page = Monitor.openPaused(session);
    var plot = page.locator("svg[aria-label='Response time']");
    page.locator("summary").click();
    var first = page.locator("details tbody tr").last();
    assertThat(first).isVisible();
    var median = first.locator("td").nth(1).textContent();
    var p95 = first.locator("td").nth(2).textContent();
    plot.press("Home");
    // At most two seconds are missing at the beginning.
    assertThat(plot).hasAttribute("aria-valuenow", Pattern.compile("^[0-3]$"));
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
            List.of(median, p95));
    Assertions.assertThat(aligned).isEqualTo(true);
  }

  @BothEngines
  void narrowPlotsMakeRoomForCountsAndKeepTimeLabelsApart(Session session) {
    var page = Monitor.openSpike(session);
    var heat = session.role(AriaRole.SLIDER, "Requests by second and latency");
    var latency = session.role(AriaRole.SLIDER, "Response time");
    var traffic = session.role(AriaRole.SLIDER, "Requests per second");
    latency.press("Home");
    latency.press("ArrowRight");
    var counts = session.role(AriaRole.GROUP, "Requests at 00:34");
    assertThat(counts).isVisible();
    for (int width : new int[] {280, 390}) {
      page.setViewportSize(width, 810);
      if (width == 390) {
        heat.evaluate(
            "svg => svg.parentElement.parentElement.lastElementChild.style.fontSize = '17px'");
      }
      var duration = Objects.requireNonNull(latency.boundingBox());
      var volume = Objects.requireNonNull(traffic.boundingBox());
      Assertions.assertThat(Math.abs(duration.x - volume.x)).isLessThan(1);
      Assertions.assertThat(Math.abs(duration.width - volume.width)).isLessThan(1);
      assertThat(traffic).hasAttribute("aria-valuetext", Pattern.compile("^00:34"));
      var plot = Objects.requireNonNull(heat.boundingBox());
      Assertions.assertThat(Objects.requireNonNull(counts.boundingBox()).y)
          .isGreaterThanOrEqualTo(plot.y + plot.height);
      var readable =
          heat.evaluate(
              """
              svg => {
                const axis = svg.parentElement.parentElement.lastElementChild;
                const ticks = [...axis.children].map(t => t.getBoundingClientRect())
                    .filter(r => r.width > 0);
                const bounds = svg.getBoundingClientRect();
                return ticks.length >= 2 && ticks[0].left >= bounds.left - 1
                    && ticks.at(-1).right <= bounds.right + 1
                    && ticks.every((r, i) => !i || r.left > ticks[i-1].right);
              }
              """);
      Assertions.assertThat(readable).isEqualTo(true);
    }
    heat.press("Home");
    assertThat(session.role(AriaRole.GROUP, "Requests at 00:33")).isVisible();
  }

  @BothEngines
  void staticReportHasTwoGapsAndAReadableTable(Session session) {
    var page = session.open("/monitor/static/");
    assertThat(session.role(AriaRole.IMG, "Response time")).isVisible();
    assertThat(session.role(AriaRole.IMG, "Requests per second")).isVisible();
    page.locator("summary").click();
    var rows = page.locator("details tbody tr");
    assertThat(rows).hasCount(58);
    assertThat(page.locator("details tbody"))
        .containsText("00:33–00:43 · Latency spike · Load simulator");
    assertThat(page.locator("details tbody"))
        .containsText("00:36 · Checkout rollout · Deployment log");
    assertThat(
            session
                .role(AriaRole.TABLE, "Period comparison")
                .locator("tbody tr")
                .last()
                .locator("td"))
        .hasText(new String[] {"+215", "+66", "+361"});
    assertThat(rows.first()).containsText("00:59");
    assertThat(rows.last()).containsText("00:00");
    assertThat(page.locator("details tbody")).not().containsText("00:16");
    assertThat(page.locator("details tbody")).not().containsText("00:17");
    assertThat(page.locator(".inspection")).containsText("Payment authorization");
    assertThat(session.role(AriaRole.IMG, "Requests by second and latency")).isVisible();
    assertThat(session.role(AriaRole.GROUP, "Range histogram")).containsText("≥700 ms");
    assertThat(page.locator("details thead")).containsText("<100 ms");
    page.setViewportSize(320, 780);
    session.assertNoSidewaysScroll();
  }

  private static void checkHint(Locator plot, double fraction) {
    assertThat(plot).isFocused();
    // The browser repositions a top-layer anchor on the next layout after scrolling or
    // resizing. Read both rectangles in the same frame and wait for that placement.
    plot.page()
        .waitForFunction(
            """
            fraction => {
              const plot = document.activeElement;
              const hint = document.getElementById(plot.getAttribute('aria-describedby'));
              if (!hint?.matches(':popover-open')) return false;
              const area = plot.getBoundingClientRect();
              const box = hint.getBoundingClientRect();
              const tick = area.left + fraction * area.width;
              const gap = Math.max(box.top - area.bottom, area.top - box.bottom);
              return tick >= box.left - 1 && tick <= box.right + 1
                  && gap >= -1 && gap <= 24 && box.left >= -1 && box.right <= innerWidth + 1;
            }
            """,
            fraction);
  }
}
