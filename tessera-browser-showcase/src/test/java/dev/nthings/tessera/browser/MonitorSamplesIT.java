package dev.nthings.tessera.browser;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.options.AriaRole;
import java.util.regex.Pattern;

/// Reading the samples of the monitor as a table.
class MonitorSamplesIT {
  @BothEngines
  void rowKeysFollowVisibleReportsAcrossGapsAndReturnToTheChart(Session session) {
    var page = Monitor.openPaused(session);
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
}
