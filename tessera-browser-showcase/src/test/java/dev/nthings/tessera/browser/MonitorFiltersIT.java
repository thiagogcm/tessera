package dev.nthings.tessera.browser;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.options.AriaRole;
import java.util.regex.Pattern;
import org.assertj.core.api.Assertions;

/// Filtering the checkouts of the monitor.
class MonitorFiltersIT {
  @BothEngines
  void filteringTheSlowTailAlignsRequestsPercentilesAndPlotsEvenWithZeroMatches(Session session) {
    var page = Monitor.openPaused(session);
    var start = session.field("Start");
    var end = session.field("End");
    Monitor.selectRange(session, 37, 2);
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
    session.assertNoSidewaysScroll();
  }

  @BothEngines
  void replacingABandAnnouncesTheResultAndKeepsOtherFilters(Session session) {
    Monitor.openSpike(session);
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
    var previous = session.button("Previous");
    previous.press("Enter");
    assertThat(rows.locator("th")).hasText(first.toArray(String[]::new));
    assertThat(previous).isDisabled();
    assertThat(previous).isFocused();
    session.button("Follow live").click();
    session.button("Pause").waitFor();
    assertThat(rows).hasCount(0);
    var count = service.locator("option:checked");
    var before = count.innerText();
    page.clock().runFor(3500);
    assertThat(service).hasValue("Shipping rates");
    assertThat(result).hasValue("No error");
    assertThat(count).not().hasText(before);
    // The feed is live again. Read both counts in one task, so they belong to the same render.
    page.waitForFunction(
        """
        () => {
          const filters = document.querySelector("[aria-label='Checkout filters']");
          const option = filters.querySelector("option[value='Shipping rates']");
          const total = filters.querySelector("strong").textContent;
          return total.startsWith(option.textContent.split(" · ")[1] + " of ");
        }
        """);
    var clear = session.button("Clear filters");
    clear.press("Enter");
    assertThat(service).hasValue("");
    assertThat(clear).isDisabled();
    assertThat(clear).isFocused();
    assertThat(session.button("Follow live")).isVisible();
  }
}
