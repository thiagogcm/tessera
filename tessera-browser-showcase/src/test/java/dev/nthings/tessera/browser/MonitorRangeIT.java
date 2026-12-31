package dev.nthings.tessera.browser;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.options.AriaRole;
import java.util.Arrays;
import java.util.Objects;
import java.util.regex.Pattern;
import org.assertj.core.api.Assertions;

/// Choosing an interval of the monitor and comparing it with the one before.
class MonitorRangeIT {
  @BothEngines
  void oneBrushedIntervalFiltersBothPlotsTotalsAndRowsAndCanRevealAPin(Session session) {
    var page = Monitor.openPaused(session);
    page.locator("summary").click();
    var rows = page.locator("details tbody tr");
    assertThat(rows).hasCount(58);
    var all = rows.allInnerTexts();
    var latency = page.locator("svg[aria-label='Response time']");
    var traffic = page.locator("svg[aria-label='Requests per second']");
    var ruler = page.locator("svg[aria-label='Latency overview']");
    var start = session.field("Start");
    var end = session.field("End");
    var domainStart = Monitor.second(start.getAttribute("aria-valuetext"));
    var expected =
        all.stream()
            .filter(row -> {
              int t = Monitor.second(row.split("\\s+")[0]) - domainStart;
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
    var page = Monitor.openPaused(session);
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
  void selectingOnlyMissingReportsKeepsControlsAndDoesNotInventIdleTraffic(Session session) {
    var page = Monitor.openPaused(session);
    var end = session.field("End");
    Monitor.selectRange(session, 16, 1);
    assertThat(session.text("No reports in this interval")).isVisible();
    assertThat(session.role(AriaRole.GROUP, "Timeline annotations")).hasCount(0);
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
  void comparingTheSpikeKeepsTheRolloutAtItsTimeWhenResizingAndPanning(Session session) {
    var page = Monitor.openPaused(session);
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

  @BothEngines
  void anUnreportedBaselineCannotSupplyACountOrDelta(Session session) {
    Monitor.openPaused(session);
    Monitor.selectRange(session, 18, 1);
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

  @BothEngines
  void aRetainedSecondKeepsItsAnnotationAtTheEdge(Session session) {
    var page = Monitor.openSpike(session);
    page.locator("summary").click();
    var start = session.field("Start");
    var end = session.field("End");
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
}
