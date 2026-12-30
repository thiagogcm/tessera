package dev.nthings.tessera.browser;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Route;
import com.microsoft.playwright.options.AriaRole;
import dev.nthings.tessera.browser.example.PublishedWeb;
import java.util.ArrayList;
import java.util.HashMap;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.DisplayName;

/// The page inline output compiles, which holds its scripts, modules and Wasm bundles.
@DisplayName("Embedded page")
class EmbeddedPageIT {

  @BothEngines
  @DisplayName("one document runs both entries and its module, sandboxed, under its own policy")
  void oneDocumentHoldsTheApplication(Session session) {
    var compiled =
        PublishedWeb.embedded(session.fixture().build(), Boolean.getBoolean("tessera.sources"));
    Assertions.assertThat(compiled.assets()).isEmpty();
    // A sandboxed document has an opaque origin, so nothing in it matches 'self'.
    var headers = new HashMap<>(compiled.headers());
    headers.computeIfPresent(
        "Content-Security-Policy", (_, policy) -> policy + "; sandbox allow-scripts");
    headers.put("Content-Type", "text/html; charset=utf-8");
    var page = session.page();
    page.route(
        session.url("/embedded"),
        route ->
            route.fulfill(new Route.FulfillOptions().setHeaders(headers).setBody(compiled.html())));
    var requests = new ArrayList<String>();
    page.onRequest(request -> {
      if (request.url().startsWith("http")) {
        requests.add(request.url());
      }
    });
    session.open("/embedded");

    assertThat(session.text("Loaded from the page")).isVisible();
    // The two images finish independently. Mounting the form above the counter can move
    // its button between pointer down and pointer up. Wait for both roots before clicking.
    assertThat(session.button("Cancel order")).isVisible();
    assertThat(session.text("Second count: 0")).isVisible();
    session.button("Second increment").click();
    assertThat(session.text("Second count: 1")).isVisible();
    session.button("Cancel order").click();
    session.field("Reason").fill("late");
    session.button("Confirm").click();
    assertThat(session.role(AriaRole.DIALOG, "Cancel this order?")).isHidden();
    assertThat(session.text("Status: cancelled, late")).isVisible();
    Assertions.assertThat(page.evaluate("window.origin")).isEqualTo("null");
    Assertions.assertThat(requests).containsExactly(session.url("/embedded"));
  }

  @BothEngines
  @DisplayName("altered embedded content fails its integrity check and keeps the fallback")
  void alteredContentKeepsTheFallback(Session session) {
    var compiled =
        PublishedWeb.embedded(session.fixture().build(), Boolean.getBoolean("tessera.sources"));
    // The declared integrity no longer matches the bytes the page holds.
    var html = compiled.html().replaceFirst("(data-tessera-image-integrity=\"sha384-)...", "$1AAA");
    var page = session.page();
    page.route(
        session.url("/embedded"),
        route ->
            route.fulfill(
                new Route.FulfillOptions()
                    .setContentType("text/html; charset=utf-8")
                    .setBody(html)));
    session.expectError("integrity");
    session.expectError("Unable to load or verify");
    session.open("/embedded");

    assertThat(page.locator("#compose [data-tessera-load-error]")).isVisible();
    assertThat(page.locator("#compose")).containsText("Loading.");
    assertThat(session.button("Second increment")).isVisible();
  }
}
