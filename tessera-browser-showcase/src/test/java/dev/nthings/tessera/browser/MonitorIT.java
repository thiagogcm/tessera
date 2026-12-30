package dev.nthings.tessera.browser;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.ForcedColors;
import com.microsoft.playwright.options.ReducedMotion;
import java.util.Arrays;
import java.util.Objects;
import java.util.regex.Pattern;
import org.assertj.core.api.Assertions;

class MonitorIT {
  @BothEngines
  void movingFromTheHeatmapToTheCountKeepsTheSelectedRequests(Session session) {
    var page = session.open("/monitor/");
    session.button("Compare spike").click();
    assertThat(session.field("Start")).hasAttribute("aria-valuetext", "00:33");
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
  void narrowPlotsMakeRoomForCountsAndKeepTimeLabelsApart(Session session) {
    var page = session.open("/monitor/");
    session.button("Compare spike").click();
    assertThat(session.field("Start")).hasAttribute("aria-valuetext", "00:33");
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
  void replacingABandAnnouncesTheResultAndKeepsOtherFilters(Session session) {
    session.open("/monitor/");
    session.button("Compare spike").click();
    var totals = session.role(AriaRole.GROUP, "Selected interval");
    var latency = session.role(AriaRole.COMBOBOX, "Latency band");
    latency.selectOption("700");
    assertThat(totals).containsText("4 requests");
    session.button("Filter <100 ms, 0 selected. Show 496 requests").click();
    assertThat(totals).containsText("496 requests · 2 errors");
    session.role(AriaRole.COMBOBOX, "Error category").selectOption("Timeout");
    session.button("Filter ≥700 ms, 0 selected. Show 4 requests").click();
    assertThat(totals).containsText("4 requests · 4 errors");
  }

  @BothEngines
  void aRetainedSecondKeepsItsAnnotationAtTheEdge(Session session) {
    var page = session.open("/monitor/");
    session.button("Compare spike").click();
    page.locator("summary").click();
    var start = session.field("Start");
    var end = session.field("End");
    assertThat(start).hasAttribute("aria-valuetext", "00:33");
    start.press("ArrowLeft");
    assertThat(start).hasAttribute("aria-valuetext", "00:32");
    end.fill("0");
    assertThat(end).hasAttribute("aria-valuetext", "00:33");
    var rows = page.locator("details tbody tr");
    assertThat(rows.first()).containsText("Latency spike");
    assertThat(rows.last()).not().containsText("Latency spike");
    end.press("ArrowRight");
    assertThat(rows.nth(1)).containsText("Latency spike");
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
    Assertions.assertThat(page.evaluate("document.documentElement.scrollWidth <= innerWidth"))
        .isEqualTo(true);
    page.keyboard().press("Escape");
    assertThat(hint).isHidden();
    assertThat(heat).isFocused();
    assertThat(latency).hasAttribute("aria-valuetext", Pattern.compile("^00:43,"));
    assertThat(page.locator(".inspection")).containsText("Pinned   /   00:38");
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

  @BothEngines
  void rowKeysFollowVisibleReportsAcrossGapsAndReturnToTheChart(Session session) {
    var page = session.open("/monitor/");
    session.button("Pause").click();
    session.button("Follow live").waitFor();
    page.locator("summary").press("Enter");
    var times = page.locator("details tbody th button");
    assertThat(times).hasCount(58);
    var plot = session.role(AriaRole.SLIDER, "Requests per second");
    var beforeGap = times.filter(new Locator.FilterOptions().setHasText("00:15"));
    beforeGap.focus();
    page.keyboard().press("ArrowUp");
    assertThat(times.filter(new Locator.FilterOptions().setHasText("00:18"))).isFocused();
    assertThat(plot).hasAttribute("aria-valuetext", Pattern.compile("^00:18,"));
    page.keyboard().press("ArrowDown");
    assertThat(beforeGap).isFocused();
    page.keyboard().press("End");
    assertThat(times.last()).isFocused();
    page.keyboard().press("Home");
    assertThat(times.first()).isFocused();
    beforeGap.focus();
    plot.press("ArrowRight");
    assertThat(plot).hasAttribute("aria-valuetext", Pattern.compile("^00:18,"));
  }

  @BothEngines
  void theSampleTableCanSetBothRangeEndsAndFollowARequestIntoTheFilteredList(Session session) {
    var page = session.open("/monitor/");
    session.button("Compare spike").press("Enter");
    assertThat(session.field("Start")).hasAttribute("aria-valuetext", "00:33");
    var summary = page.locator("summary");
    summary.press("Enter");
    var times = page.locator("details tbody th button");
    var dialog = session.role(AriaRole.DIALOG, "Checkout details");
    var slowSecond = times.filter(new Locator.FilterOptions().setHasText("00:38"));
    assertThat(times).hasCount(11);
    // Tab past the scrollable table region to its single keyboard entry point.
    page.keyboard().press("Tab");
    page.keyboard().press("Tab");
    assertThat(times.first()).isFocused();
    for (int i = 0; i < 6; i++) {
      page.keyboard().press("ArrowDown");
    }
    page.keyboard().press("Enter");
    assertThat(dialog).containsText("00:37");
    session.button("Set start here").press("Enter");
    assertThat(session.field("Start")).hasAttribute("aria-valuetext", "00:37");
    assertThat(times.last()).isFocused();
    page.keyboard().press("ArrowUp");
    assertThat(slowSecond).isFocused();
    page.keyboard().press("ArrowUp");
    page.keyboard().press("Enter");
    session.button("Set end here").press("Enter");
    assertThat(session.field("End")).hasAttribute("aria-valuetext", "00:39");
    assertThat(times).hasText(new String[] {"00:39", "00:38", "00:37"});
    assertThat(session.role(AriaRole.GROUP, "Selected interval")).containsText("494 requests");
    assertThat(session.text("Previous · 00:34 – 00:36")).isVisible();
    slowSecond.press("Enter");
    var band = session.role(AriaRole.COMBOBOX, "Band in this second");
    band.selectOption("700");
    var checkout = session.role(AriaRole.COMBOBOX, "Checkout, slowest first");
    assertThat(checkout).hasValue("C38-108");
    checkout.selectOption("C38-66");
    var detail = dialog.getByRole(AriaRole.STATUS);
    assertThat(detail).containsText("C38-66 · 00:38 · Payment authorization · Timeout · 700 ms");
    page.setViewportSize(360, 725);
    assertThat(dialog).isInViewport();
    page.keyboard().press("Escape");
    assertThat(slowSecond).isFocused();
    assertThat(slowSecond).isInViewport();
    var filter = session.role(AriaRole.COMBOBOX, "Latency band");
    assertThat(filter).hasValue("");
    var count = session.button("Inspect ≥700 ms at 00:38, 4 requests");
    count.press("Enter");
    assertThat(band).hasValue("700");
    assertThat(checkout).hasValue("C38-108");
    session.button("Filter charts by ≥700 ms").press("Enter");
    assertThat(filter).hasValue("700");
    session.button("View checkouts").press("Enter");
    var request = session.button("Open checkout C38-66");
    request.press("Enter");
    assertThat(detail).containsText("C38-66 · 00:38 · Payment authorization · Timeout · 700 ms");
    session.button("Pin second").press("Enter");
    assertThat(request).isFocused();
    assertThat(page.locator(".inspection")).containsText("Pinned   /   00:38");
  }

  @BothEngines
  void markerAndLabelsTrackTheSvgInsideARightToLeftDocument(Session session) {
    var page = session.open("/monitor/");
    session.button("Pause").click();
    session.button("Follow live").waitFor();
    var plot = page.locator("svg[aria-label='Response time']");
    page.locator("summary").click();
    var first = page.locator("details tbody tr").last();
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
    Assertions.assertThat(page.evaluate("document.documentElement.scrollWidth <= innerWidth"))
        .isEqualTo(true);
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
  void holdingTheBrushFreezesTheDomainAndCancelCatchesUpWithoutMovingThePin(Session session) {
    var page = session.page();
    page.clock().install();
    session.open("/monitor/");
    session.button("Pin peak").click();
    session.button("Follow live").click();
    session.button("Pause").waitFor();
    var pin = page.locator(".inspection");
    assertThat(pin).containsText("Pinned");
    var reading = pin.textContent().split("/", 2)[1];
    var ruler = page.locator("svg[aria-label='Latency overview']");
    ruler.scrollIntoViewIfNeeded();
    var box = ruler.boundingBox();
    page.mouse().move(box.x + box.width * .7, box.y + 10);
    page.mouse().down();
    page.mouse().move(box.x + box.width * .3, box.y + 10);
    var end = session.field("End");
    var held = end.getAttribute("aria-valuetext");
    page.clock().runFor(3000);
    assertThat(end).hasAttribute("aria-valuetext", held);
    page.keyboard().press("Escape");
    page.mouse().up();
    page.clock().runFor(1500);
    assertThat(end).not().hasAttribute("aria-valuetext", held);
    assertThat(pin).containsText(reading);
    assertThat(session.button("Pause")).isVisible();
  }

  @BothEngines
  void bothPlotsUseTheSameCursorAndFreezeOneSnapshot(Session session) {
    var page = session.open("/monitor/");
    session.button("Pause").click();
    var latency = page.locator("svg[aria-label='Response time']");
    var rate = page.locator("svg[aria-label='Requests per second']");
    session.button("Follow live").waitFor();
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
    Assertions.assertThat(page.evaluate("document.documentElement.scrollWidth <= innerWidth"))
        .isEqualTo(true);
  }

  @BothEngines
  void keyboardNavigationDescribesTheSelectionAndKeepsFocusAtBothLimits(Session session) {
    session.open("/monitor/");
    session.button("Pause").press("Enter");
    session.button("Follow live").waitFor();
    var overview = session.role(AriaRole.IMG, "Latency overview");
    var start = session.field("Start");
    var end = session.field("End");
    overview.press("=");
    assertThat(start).hasValue("15");
    overview.press("ArrowRight");
    assertThat(start).hasValue("18");
    assertThat(overview).isFocused();
    var selection =
        "Selected "
            + start.getAttribute("aria-valuetext")
            + " to "
            + end.getAttribute("aria-valuetext");
    assertThat(overview).hasAccessibleDescription(Pattern.compile("^" + selection));
    var status =
        session
            .page()
            .getByRole(AriaRole.STATUS)
            .filter(new Locator.FilterOptions().setHasText(selection));
    assertThat(status).isVisible();
    var earlier = session.button("Earlier");
    for (int i = 0; i < 5; i++) {
      earlier.press("Enter");
    }
    assertThat(start).hasValue("0");
    assertThat(earlier).isDisabled();
    assertThat(earlier).isFocused();
    assertThat(earlier).hasCSS("opacity", "0.5");
    earlier.press("Tab");
    var later = session.button("Later");
    assertThat(later).isFocused();
    for (int i = 0; i < 6; i++) {
      later.press("Enter");
    }
    assertThat(later).isDisabled();
    assertThat(later).isFocused();
    overview.press("Home");
    assertThat(start).hasValue("0");
    assertThat(overview)
        .hasAccessibleDescription(
            Pattern.compile(
                "Selected "
                    + start.getAttribute("aria-valuetext")
                    + " to "
                    + end.getAttribute("aria-valuetext")));
    session.button("Follow live").press("Enter");
    session.button("Pause").waitFor();
    assertThat(
            session
                .page()
                .getByRole(AriaRole.STATUS)
                .filter(new Locator.FilterOptions().setHasText("Selected ")))
        .hasCount(0);
  }

  @BothEngines
  void tappingTheOverviewOpensAPresetThenRecentersTheEditedRange(Session session) {
    var page = session.open("/monitor/");
    session.button("Pause").click();
    session.button("Follow live").waitFor();
    var overview = session.role(AriaRole.IMG, "Latency overview");
    var start = session.field("Start");
    var latency = session.role(AriaRole.SLIDER, "Response time");
    overview.scrollIntoViewIfNeeded();
    var box = Objects.requireNonNull(overview.boundingBox());
    page.mouse().click(box.x + 2, box.y + 10);
    assertThat(latency).hasAttribute("aria-valuemax", "14");
    assertThat(start).hasValue("0");
    assertThat(session.button("Earlier")).isDisabled();
    assertThat(session.button("15 s")).hasAttribute("aria-pressed", "true");
    start.press("ArrowRight");
    assertThat(latency).hasAttribute("aria-valuemax", "13");
    assertThat(session.button("15 s")).hasAttribute("aria-pressed", "false");
    overview.scrollIntoViewIfNeeded();
    box = Objects.requireNonNull(overview.boundingBox());
    page.mouse().click(box.x + box.width - 2, box.y + 10);
    assertThat(start).hasValue("46");
    assertThat(latency).hasAttribute("aria-valuemax", "13");
    assertThat(session.button("Later")).isDisabled();
    session.button("Earlier").evaluate("button => { button.click(); button.click(); }");
    assertThat(start).hasValue("36");
  }

  @BothEngines
  void oneBrushedIntervalFiltersBothPlotsTotalsAndRowsAndCanRevealAPin(Session session) {
    var page = session.open("/monitor/");
    session.button("Pause").click();
    session.button("Follow live").waitFor();
    page.locator("summary").click();
    var rows = page.locator("details tbody tr");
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
    var totals = session.role(AriaRole.GROUP, "Selected interval");
    int requests = 0;
    int errors = 0;
    int[] bands = new int[8];
    for (var row : expected) {
      var cells = row.split("\\s+");
      requests += Integer.parseInt(cells[1]);
      errors += Integer.parseInt(cells[4]);
      for (int i = 0; i < bands.length; i++) {
        // The histogram runs from slow to fast. Table columns run from fast to slow.
        bands[i] += Integer.parseInt(cells[6 + bands.length - 1 - i]);
      }
    }
    assertThat(totals).containsText(requests + " requests · " + errors + " error");
    Assertions.assertThat(Arrays.stream(bands).sum()).isEqualTo(requests);
    assertThat(session.role(AriaRole.GROUP, "Range histogram").locator("dd"))
        .hasText(Arrays.stream(bands).mapToObj(Integer::toString).toArray(String[]::new));
    assertThat(session.role(AriaRole.SLIDER, "Requests by second and latency"))
        .hasAttribute("aria-valuemax", "20");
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
    var totals = session.role(AriaRole.GROUP, "Selected interval");
    assertThat(totals).containsText("0 of 2 seconds reported");
    assertThat(totals).not().containsText("requests");
    assertThat(session.button("Pin peak")).hasCount(0);
    var distribution = session.role(AriaRole.GROUP, "Latency distribution");
    assertThat(distribution).containsText("No latency estimate");
    assertThat(session.role(AriaRole.GROUP, "Range histogram")).hasCount(0);
    page.locator("summary").click();
    var rows = page.locator("details tbody tr");
    assertThat(rows).hasCount(2);
    var traffic = session.role(AriaRole.SLIDER, "Requests per second");
    traffic.press("Home");
    assertThat(traffic)
        .hasAttribute("aria-valuetext", Pattern.compile("^00:16, no report, previous 00:14,"));
    assertThat(rows.last()).containsText("No report");
    assertThat(rows.last()).containsText("00:14");
    rows.last().locator("button").press("Enter");
    var earlier = session.role(AriaRole.DIALOG, "Checkout details");
    assertThat(earlier).containsText("00:14");
    page.keyboard().press("Escape");
    assertThat(rows.last().locator("button")).isFocused();
    end.press("ArrowRight");
    assertThat(rows).hasCount(3);
    assertThat(totals).containsText("1 of 3 seconds reported");
    assertThat(session.button("Pin peak")).isVisible();
    var p95 = page.locator("details tbody tr td").nth(2).textContent();
    assertThat(distribution).containsText("p95 · " + p95 + " ms");
  }

  @BothEngines
  void inspectingAHeatmapColumnUpdatesBothPlotsAndReportsTheActualBucketCounts(Session session) {
    var page = session.open("/monitor/");
    session.button("Pause").click();
    session.button("Follow live").waitFor();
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
  void clickingAGapClearsThePreviewAndAnExpiredPinKeepsItsOriginalReading(Session session) {
    var page = session.open("/monitor/");
    session.button("Pause").click();
    session.button("Follow live").waitFor();
    var heat = session.role(AriaRole.SLIDER, "Requests by second and latency");
    var from = second(session.field("Start").getAttribute("aria-valuetext"));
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
  void filteringTheSlowTailAlignsRequestsPercentilesAndPlotsEvenWithZeroMatches(Session session) {
    var page = session.open("/monitor/");
    session.button("Pause").click();
    session.button("Follow live").waitFor();
    var start = session.field("Start");
    var end = session.field("End");
    int first = 37 - second(start.getAttribute("aria-valuetext"));
    start.fill(Integer.toString(first));
    assertThat(end).hasAttribute("max", Integer.toString(58 - first));
    end.fill("1");
    var totals = session.role(AriaRole.GROUP, "Selected interval");
    assertThat(totals).containsText("00:37 – 00:39");

    var service = session.role(AriaRole.COMBOBOX, "Service");
    var result = session.role(AriaRole.COMBOBOX, "Error category");
    var band = session.role(AriaRole.COMBOBOX, "Latency band");
    var histogram = session.role(AriaRole.GROUP, "Range histogram");
    var tail =
        histogram.getByRole(
            AriaRole.BUTTON,
            new Locator.GetByRoleOptions().setName(Pattern.compile("^Filter ≥700 ms,")));
    var count = Integer.parseInt(tail.textContent());
    Assertions.assertThat(count).isPositive();
    result.selectOption("Timeout");
    tail.press("Enter");
    assertThat(tail).hasAttribute("aria-pressed", "true");
    assertThat(band).hasValue("700");
    assertThat(totals).containsText(count + " requests · " + count + " errors");
    var comparison = session.role(AriaRole.TABLE, "Period comparison");
    assertThat(comparison.locator("tbody tr").nth(1).locator("td"))
        .hasText(new String[] {"0", "0", "—"});
    assertThat(comparison.locator("tbody tr").last().locator("td"))
        .hasText(new String[] {"+" + count, "+" + count, "—"});
    session.button("View checkouts").click();
    var matches =
        session.role(AriaRole.TABLE, "Matching checkouts, newest second first").locator("tbody tr");
    assertThat(matches).hasCount(count);
    var times =
        matches.locator("td:last-child").allTextContents().stream()
            .mapToInt(ms -> Integer.parseInt(ms.split(" ")[0]))
            .sorted()
            .toArray();
    Assertions.assertThat(times[0]).isGreaterThanOrEqualTo(700);
    Assertions.assertThat(matches.locator("th").allTextContents()).doesNotHaveDuplicates();
    for (var checkout : matches.all()) {
      assertThat(checkout).containsText("00:38");
      assertThat(checkout).containsText("Payment authorization");
      assertThat(checkout).containsText("Timeout");
    }
    int p95 = times[Math.ceilDiv(95 * count, 100) - 1];
    var distribution = session.role(AriaRole.GROUP, "Latency distribution");
    assertThat(distribution).containsText("p95 · " + p95 + " ms");
    var latency = session.role(AriaRole.SLIDER, "Response time");
    var traffic = session.role(AriaRole.SLIDER, "Requests per second");
    traffic.press("ArrowLeft");
    assertThat(latency)
        .hasAttribute(
            "aria-valuetext", Pattern.compile("00:38, p95 " + p95 + " ms, " + count + " requests"));
    var heat = session.role(AriaRole.SLIDER, "Requests by second and latency");
    assertThat(heat)
        .hasAttribute("aria-valuetext", Pattern.compile("≥700 ms, " + count + " requests"));
    page.locator("summary").click();
    var samples = page.locator("details tbody tr");
    assertThat(samples).hasCount(3);
    assertThat(samples.nth(1).locator("td").first()).hasText(Integer.toString(count));
    assertThat(samples.first().locator("td").first()).hasText("0");
    assertThat(samples.last().locator("td").nth(2)).hasText("—");
    session.button("Pin peak").click();
    var detail = page.locator(".inspection");
    assertThat(detail).containsText("Pinned");

    service.selectOption("Inventory lookup");
    assertThat(session.role(AriaRole.GROUP, "Checkout filters")).containsText("No checkouts match");
    assertThat(totals).containsText("3 of 3 seconds reported");
    assertThat(totals).containsText("0 requests · 0 errors");
    assertThat(histogram.locator("dd"))
        .hasText(new String[] {"0", "0", "0", "0", "0", "0", "0", "0"});
    assertThat(distribution).not().containsText("p95 ·");
    assertThat(matches).hasCount(0);
    assertThat(traffic).hasAttribute("aria-valuetext", Pattern.compile("0 requests"));
    assertThat(detail).containsText("different filters");
    assertThat(service.locator("option").first()).containsText("All · " + count);
    session.button("Reveal pin").click();
    assertThat(service).hasValue("");
    assertThat(matches).hasCount(count);
    assertThat(detail).containsText("Pinned   /   00:38");
    service.selectOption("Inventory lookup");
    assertThat(matches).hasCount(0);
    service.selectOption("");
    assertThat(matches).hasCount(count);
    assertThat(result).hasValue("Timeout");
    assertThat(band).hasValue("700");
    assertThat(start).hasAttribute("aria-valuetext", "00:37");
    assertThat(end).hasAttribute("aria-valuetext", "00:39");
    page.setViewportSize(320, 780);
    Assertions.assertThat(page.evaluate("document.documentElement.scrollWidth <= innerWidth"))
        .isEqualTo(true);
  }

  @BothEngines
  void pagingAndResumingPreserveTheChosenPopulationUntilCleared(Session session) {
    var page = session.page();
    page.clock().install();
    session.open("/monitor/");
    var service = session.role(AriaRole.COMBOBOX, "Service");
    var result = session.role(AriaRole.COMBOBOX, "Error category");
    service.waitFor();
    // Both native inputs arrive in the same frame, before either select is rebound.
    session
        .role(AriaRole.GROUP, "Checkout filters")
        .locator("select")
        .evaluateAll(
            """
            menus => {
              for (const value of ["Shipping rates", "No error"]) {
                const menu = menus.find(m => Array.from(m.options).some(o => o.value === value));
                menu.value = value;
                menu.dispatchEvent(new Event("input", {bubbles: true}));
              }
            }
            """);
    session.button("Follow live").waitFor();
    assertThat(service).hasValue("Shipping rates");
    assertThat(result).hasValue("No error");
    session.button("View checkouts").click();
    var rows =
        session.role(AriaRole.TABLE, "Matching checkouts, newest second first").locator("tbody tr");
    assertThat(rows.first()).containsText("Shipping rates");
    assertThat(rows.first()).containsText("No error");
    var first = rows.locator("th").allTextContents();
    session.button("Next").click();
    assertThat(rows.first().locator("th")).not().hasText(first.getFirst());
    Assertions.assertThat(rows.locator("th").allTextContents()).doesNotContainAnyElementsOf(first);
    session.button("Previous").click();
    assertThat(rows.locator("th")).hasText(first.toArray(String[]::new));
    session.button("Follow live").click();
    session.button("Pause").waitFor();
    assertThat(rows).hasCount(0);
    var count = service.locator("option:checked");
    var before = count.innerText();
    page.clock().runFor(3500);
    assertThat(service).hasValue("Shipping rates");
    assertThat(result).hasValue("No error");
    assertThat(count).not().hasText(before);
    var shipping = count.innerText().split(" · ")[1];
    assertThat(session.role(AriaRole.GROUP, "Checkout filters").locator("strong"))
        .containsText(shipping + " of ");
    session.button("Clear filters").click();
    assertThat(service).hasValue("");
    assertThat(session.button("Clear filters")).isDisabled();
    assertThat(session.button("Follow live")).isVisible();
  }

  @BothEngines
  void comparingTheSpikeKeepsTheRolloutAtItsTimeWhenResizingAndPanning(Session session) {
    var page = session.open("/monitor/");
    session.button("Pause").click();
    session.button("Follow live").waitFor();
    var comparison = session.role(AriaRole.TABLE, "Period comparison");
    assertThat(comparison).hasCount(0);
    page.locator("summary").click();
    var samples = page.locator("details tbody tr");
    var earlier = samples.filter(new Locator.FilterOptions().setHasText("00:25"));
    var p95 = earlier.locator("td").nth(2).textContent();
    session.button("Compare spike").press("Enter");
    assertThat(session.field("Start")).hasAttribute("aria-valuetext", "00:33");
    assertThat(session.field("End")).hasAttribute("aria-valuetext", "00:43");
    assertThat(session.field("Start").locator("..")).containsText("00:33");
    assertThat(session.field("End").locator("..")).containsText("00:43");
    assertThat(comparison.locator("tbody tr").last().locator("td"))
        .hasText(new String[] {"+215", "+66", "+361"});
    var rollout = samples.filter(new Locator.FilterOptions().setHasText("Checkout rollout"));
    assertThat(rollout).containsText("00:36 · Checkout rollout · Deployment log");
    assertThat(rollout).containsText("00:25, p95 " + p95 + " ms");
    var plot = session.role(AriaRole.SLIDER, "Response time");
    plot.press("Home");
    for (int i = 0; i < 3; i++) {
      plot.press("ArrowRight");
    }
    assertThat(plot)
        .hasAttribute(
            "aria-valuetext", Pattern.compile("00:36, .*previous 00:25, .*Checkout rollout"));
    assertThat(session.text("Previous p95 " + p95 + " ms")).isVisible();
    checkRollout(plot, .3);
    page.setViewportSize(360, 760);
    checkRollout(plot, .3);
    session.button("Earlier").click();
    assertThat(session.field("Start")).hasAttribute("aria-valuetext", "00:28");
    checkRollout(plot, .8);
    session.button("Earlier").click();
    assertThat(session.field("Start")).hasAttribute("aria-valuetext", "00:23");
    assertThat(plot).not().containsText("Checkout rollout");
    assertThat(session.role(AriaRole.IMG, "Latency overview")).containsText("Checkout rollout");
    assertThat(comparison.locator("tbody tr").last().locator("td"))
        .hasText(new String[] {"—", "—", "—"});
  }

  private static void checkRollout(Locator plot, double fraction) {
    var offset =
        plot.evaluate(
            """
            svg => {
              const line = Array.from(svg.querySelectorAll("line"))
                  .find(mark => mark.textContent.includes("Checkout rollout"));
              const bounds = svg.getBoundingClientRect();
              const mark = line.getBoundingClientRect();
              // Firefox includes the stroke in this box. The center is the event time in both engines.
              return (mark.left + mark.width / 2 - bounds.left) / bounds.width;
            }
            """);
    Assertions.assertThat(((Number) offset).doubleValue())
        .isCloseTo(fraction, Assertions.within(.002));
  }

  @BothEngines
  void anUnreportedBaselineCannotSupplyACountOrDelta(Session session) {
    session.open("/monitor/");
    session.button("Pause").click();
    session.button("Follow live").waitFor();
    var start = session.field("Start");
    var end = session.field("End");
    int first = 18 - second(start.getAttribute("aria-valuetext"));
    start.fill(Integer.toString(first));
    assertThat(end).hasAttribute("max", Integer.toString(58 - first));
    end.fill("0");
    assertThat(session.role(AriaRole.GROUP, "Selected interval"))
        .containsText("2 of 2 seconds reported");
    assertThat(session.text("0 of 2 seconds reported")).isVisible();
    var comparison = session.role(AriaRole.TABLE, "Period comparison");
    assertThat(comparison.locator("tbody tr").nth(1).locator("td"))
        .hasText(new String[] {"—", "—", "—"});
    assertThat(comparison.locator("tbody tr").last().locator("td"))
        .hasText(new String[] {"—", "—", "—"});
    var plot = session.role(AriaRole.SLIDER, "Response time");
    plot.press("Home");
    assertThat(plot).hasAttribute("aria-valuetext", Pattern.compile("previous 00:16, no report"));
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
}
