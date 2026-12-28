package dev.nthings.tessera.browser;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Route;
import java.util.ArrayList;

class WaterfallIT {
  @BothEngines
  void staticLinksReachFullDetails(Session session) {
    var page = session.open("/waterfall/static/");
    var bank =
        page.locator("a")
            .filter(
                new com.microsoft.playwright.Locator.FilterOptions().setHasText("Authorize card"));
    assertThat(bank).containsText("82 ms");
    bank.click();
    assertThat(page.locator(":target")).containsText("Bank authorization");
    assertThat(page.locator("script[type=module]")).hasCount(0);
  }

  @BothEngines
  void selectionAndFocusSurviveStartupAndReorder(Session session) {
    var held = new ArrayList<Route>();
    var page = session.page();
    page.route("**/*.wasm", held::add);
    session.open("/waterfall/");
    var bank = page.locator("a[href$='detail-bank']");
    bank.click();
    bank.focus();
    page.waitForCondition(() -> !held.isEmpty());
    page.unrouteAll();
    held.forEach(Route::resume);
    assertThat(bank).hasAttribute("aria-current", "true");
    assertThat(bank).isFocused();
    session.button("Longest first").click();
    assertThat(bank).hasAttribute("aria-current", "true");
    assertThat(page.locator("[role=status]")).containsText("Bank authorization");
    page.locator("a[href$='detail-lock']").press("Enter");
    assertThat(page.locator("[role=status]")).containsText("one fifth");
    page.goBack();
    assertThat(page.locator("[role=status]")).containsText("Bank authorization");
  }
}
