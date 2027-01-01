package dev.nthings.tessera.browser;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.microsoft.playwright.Route;
import com.microsoft.playwright.options.AriaRole;

class NumericWorkersIT {
  @BothEngines
  void comparesSuccessiveProjectionsInRateOrder(Session session) {
    var page = session.open("/savings/");
    var result = page.getByRole(AriaRole.STATUS);
    assertThat(result).hasText("Year 1 · $1020.00 at 2% · $1050.00 at 5%");
    session.button("Add one year").click();
    assertThat(result).hasText("Year 2 · $1040.40 at 2% · $1102.50 at 5%");
    session.button("Add one year").click();
    assertThat(result).hasText("Year 3 · $1061.21 at 2% · $1157.63 at 5%");
    assertThat(page.workers()).hasSize(2);
  }

  @BothEngines
  void aBrokenReplyStopsTheEntireCalculation(Session session) {
    var page = session.page();
    page.route(
        "**/workers/rates-*/worker.js",
        route ->
            route.fulfill(
                new Route.FulfillOptions()
                    .setContentType("text/javascript")
                    .setBody(
                        "self.onmessage=({data})=>{if(data.index===1)postMessage({...data,batch:data.batch+1});}")));
    session.open("/savings/");
    assertThat(page.getByRole(AriaRole.STATUS)).hasText("Calculation unavailable (DECODE)");
    assertThat(session.button("Add one year")).isDisabled();
    page.waitForCondition(() -> page.workers().isEmpty());
  }
}
