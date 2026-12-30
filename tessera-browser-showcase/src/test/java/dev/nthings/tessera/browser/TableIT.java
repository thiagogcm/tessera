package dev.nthings.tessera.browser;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.options.AriaRole;
import org.junit.jupiter.api.DisplayName;

@DisplayName("Sortable service report")
class TableIT {
  @BothEngines
  @DisplayName(
      "pointer and keyboard ordering preserve the open row and focused heading across card layout")
  void order(Session session) {
    var page = session.open("/tables/");
    var table = session.role(AriaRole.TABLE, "Request latency");
    var latency = session.button("Latency");
    assertThat(latency).isVisible();
    var names = table.locator("tbody th");
    assertThat(names).hasText(new String[] {"Checkout", "Stock", "Payment", "Catalog"});
    table.locator("tbody tr:first-child summary").click();
    assertThat(session.text("Paris")).isVisible();

    latency.click();
    assertThat(names).hasText(new String[] {"Catalog", "Stock", "Payment", "Checkout"});
    assertThat(table.locator("tbody tr:last-child details")).hasAttribute("open", "");
    assertThat(table.locator("[aria-sort]")).hasCount(1);
    assertThat(session.role(AriaRole.COLUMNHEADER, "Latency"))
        .hasAttribute("aria-sort", "ascending");
    latency.press("Enter");
    assertThat(names.first()).hasText("Checkout");
    assertThat(latency).isFocused();
    assertThat(session.text("Paris")).isVisible();

    page.setViewportSize(390, 840);
    assertThat(latency).isFocused();
    page.keyboard().press("Shift+Tab");
    var service = session.button("Service");
    assertThat(service).isFocused();
    page.keyboard().press("Space");
    assertThat(names).hasText(new String[] {"Catalog", "Checkout", "Payment", "Stock"});
    assertThat(service).isFocused();
    assertThat(table.locator("[aria-sort]")).hasCount(1);
    assertThat(session.role(AriaRole.COLUMNHEADER, "Service"))
        .hasAttribute("aria-sort", "ascending");
    assertThat(session.text("Paris")).isVisible();
    latency.click();
    assertThat(names).hasText(new String[] {"Catalog", "Stock", "Payment", "Checkout"});
  }

  @BothEngines
  @DisplayName("the static report has the same initial order without inert sort controls")
  void staticReport(Session session) {
    session.open("/tables/static/");
    var table = session.role(AriaRole.TABLE, "Request latency");
    assertThat(table.locator("tbody th"))
        .hasText(new String[] {"Checkout", "Stock", "Payment", "Catalog"});
    assertThat(table.locator("thead button")).hasCount(0);
    assertThat(table.locator("th[aria-sort=descending]")).hasAccessibleName("Latency");
  }
}
