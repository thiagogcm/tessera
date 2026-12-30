package dev.nthings.tessera.browser;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.options.AriaRole;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import org.assertj.core.api.Assertions;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.DisplayName;

/// Loading the published bundles through the shipped bootstrap: the full policy at root and nested
/// asset bases, and usable fallbacks when a resource, the browser, or a mount fails.
@DisplayName("Bundle loading")
class BundleLoadingIT {
  @BothEngines
  @DisplayName("both entries mount and work under the full policy at root and nested asset bases")
  void entriesRunUnderTheFullPolicy(Session session) {
    var fixture = session.fixture();
    verifyHome(session, fixture.rootServer().baseUrl());
    verifyHome(session, fixture.server().baseUrl());
  }

  private static void verifyHome(Session session, String origin) {
    var page = session.page();
    var resources = new ArrayList<String>();
    page.onRequest(request -> {
      if (request.url().contains("/wasm/")) {
        resources.add(request.url());
      }
    });
    var response = Objects.requireNonNull(page.navigate(origin + "/"));
    Assertions.assertThat(response.headers().get("content-security-policy"))
        .contains("script-src 'self'", "style-src 'self'")
        .doesNotContain("'unsafe-inline'", "'unsafe-eval'");

    var name = session.field("Name");
    name.fill("Ada");
    session.button("Increment").click();
    assertThat(page.getByRole(AriaRole.STATUS)).hasText("Count: 1");
    assertThat(name).hasValue("Ada");
    session.button("Second increment").click();
    assertThat(session.text("Second count: 1")).isVisible();

    // The bootstrap, and each entry's launcher and image, load once.
    Assertions.assertThat(resources).doesNotHaveDuplicates();
  }

  @BothEngines
  @DisplayName("a failing resource keeps that entry's fallback usable while the other entry mounts")
  void failingResourcesKeepTheFallback(Session session) {
    var site = session.fixture().site();
    var home = Jsoup.parse(Objects.requireNonNull(site.pages().get("/")));
    var app = home.expectFirst("#app");
    var launcher = app.attr("data-tessera-entry");
    var image = app.attr("data-tessera-image");
    var otherImage = home.expectFirst("#counter").attr("data-tessera-image");
    var imageBytes = Objects.requireNonNull(site.assets().get(image)).content();
    var otherImageBytes = Objects.requireNonNull(site.assets().get(otherImage)).content();
    var page = session.page();
    session.expectError("Unable to load or verify");
    session.expectError("Failed to load resource");
    session.expectError("Failed to find a valid digest");
    session.expectError("integrity");
    session.expectError("None of the");
    session.expectError("Loading failed for the <script>");

    record Failure(String name, String url, Consumer<Route> handler) {}
    var failures =
        List.of(
            new Failure(
                "missing image",
                image,
                route -> route.fulfill(new Route.FulfillOptions().setStatus(404))),
            new Failure(
                "image with other content",
                image,
                route ->
                    route.fulfill(
                        new Route.FulfillOptions()
                            .setContentType("application/wasm")
                            .setBodyBytes(otherImageBytes))),
            new Failure(
                "image with a wrong media type",
                image,
                route ->
                    route.fulfill(
                        new Route.FulfillOptions()
                            .setContentType("application/octet-stream")
                            .setBodyBytes(imageBytes))),
            new Failure("image download aborted", image, Route::abort),
            new Failure(
                "missing launcher",
                launcher,
                route -> route.fulfill(new Route.FulfillOptions().setStatus(404))),
            new Failure(
                "modified launcher",
                launcher,
                route ->
                    route.fulfill(
                        new Route.FulfillOptions()
                            .setContentType("text/javascript")
                            .setBody("globalThis.modifiedLauncher = true;"))));
    for (var failure : failures) {
      page.route("**" + failure.url(), failure.handler());
      try {
        session.open("/");
        var host = page.locator("#app");
        assertThat(host.getByRole(AriaRole.STATUS)).isVisible();
        assertThat(host.getByRole(AriaRole.LINK)).hasText("Open the static guide");
        var notes = session.field("Fallback notes");
        notes.fill("Editable while Java is unavailable");
        assertThat(notes).hasValue("Editable while Java is unavailable");
        session.button("Second increment").click();
        assertThat(session.text("Second count: 1")).isVisible();
        Assertions.assertThat(page.evaluate("globalThis.modifiedLauncher")).isNull();
      } catch (AssertionError e) {
        throw new AssertionError(failure.name() + ": " + e.getMessage(), e);
      } finally {
        page.unrouteAll();
      }
    }
  }

  @BothEngines
  @DisplayName(
      "a browser without the required Wasm features keeps every fallback and loads nothing")
  void unsupportedBrowsersKeepTheFallback(Session session) {
    var page = session.page();
    var requested = new ArrayList<String>();
    page.onRequest(request -> requested.add(request.url()));
    page.addInitScript("WebAssembly.validate = () => false");
    session.expectError("WebAssembly GC");
    session.open("/");

    assertThat(page.locator("#app").getByRole(AriaRole.STATUS)).isVisible();
    assertThat(page.locator("#counter").getByRole(AriaRole.STATUS)).isVisible();
    assertThat(page.getByRole(AriaRole.LINK)).hasText("Open the static guide");
    assertThat(session.text("Counter is unavailable.")).isVisible();
    assertThat(session.field("Fallback notes")).isEditable();
    assertThat(session.button("Retry")).hasCount(0);
    Assertions.assertThat(requested).noneMatch(url -> url.endsWith(".wasm"));
  }

  @BothEngines
  @DisplayName("a press or an approaching viewport starts a bundle, and nothing loads before it")
  void activationDelaysTheDownload(Session session) {
    var page = session.page();
    var home =
        Jsoup.parse(Objects.requireNonNull(session.fixture().site().pages().get("/activation")));
    var app = home.expectFirst("#app");
    var requested = new ArrayList<String>();
    page.onRequest(request -> requested.add(request.url()));
    session.open("/activation/");
    var progress = page.locator("#app--progress");
    assertThat(progress).hasCSS("inline-size", "0px");

    session.button("About the download").click();
    assertThat(session.text("The application runs locally.")).isVisible();
    page.keyboard().press("Escape");
    Assertions.assertThat(requested).noneMatch(url -> url.endsWith(app.attr("data-tessera-image")));

    session.button("Start").click();
    session.button("Increment").click();
    assertThat(page.getByRole(AriaRole.STATUS)).hasText("Count: 1");
    Assertions.assertThat(requested).anyMatch(url -> url.endsWith(app.attr("data-tessera-image")));
    var counter = page.locator("#counter");
    assertThat(counter).hasText("The counter is not running yet.");
    counter.scrollIntoViewIfNeeded();
    session.button("Second increment").click();
    assertThat(session.text("Second count: 1")).isVisible();
  }

  @BothEngines
  @DisplayName("start stays disabled without scripting and ordinary controls remain usable")
  void noScripts(Session session) {
    var browser = Objects.requireNonNull(session.page().context().browser());
    try (var page = browser.newPage(new Browser.NewPageOptions().setJavaScriptEnabled(false))) {
      page.navigate(session.url("/activation/"));
      assertThat(
              page.getByText(
                  "Start", new com.microsoft.playwright.Page.GetByTextOptions().setExact(true)))
          .isDisabled();
      page.getByText("About the download").click();
      assertThat(page.getByText("The application runs locally.")).isVisible();
    }
  }

  @BothEngines
  @DisplayName("one keyboard retry recovers a failed image without reloading or overflowing")
  void retryAfterOutage(Session session) {
    var page = session.page();
    var images = new ArrayList<String>();
    page.onRequest(request -> {
      if (request.url().endsWith(".wasm")) {
        images.add(request.url());
      }
    });
    session.expectError("Unable to load or verify");
    session.expectError("Failed to load resource");
    page.route(
        "**/*.wasm",
        route -> route.fulfill(new Route.FulfillOptions().setStatus(503)),
        new com.microsoft.playwright.Page.RouteOptions().setTimes(1));
    page.setViewportSize(320, 844);
    session.open("/activation/");
    session.button("Start").press("Enter");
    var retry = session.button("Retry");
    assertThat(retry).isFocused();
    for (int width : List.of(320, 390)) {
      page.setViewportSize(width, 844);
      Assertions.assertThat(page.evaluate("document.documentElement.scrollWidth <= innerWidth"))
          .isEqualTo(true);
    }
    retry.press("Enter");
    session.button("Increment").click();
    assertThat(page.getByRole(AriaRole.STATUS)).hasText("Count: 1");
    Assertions.assertThat(images).hasSize(2).containsOnly(images.getFirst());
  }

  @BothEngines
  @DisplayName("a failed launcher retires an in-flight download before retry")
  void lateDownload(Session session) {
    var page = session.page();
    var fallback =
        Jsoup.parse(Objects.requireNonNull(session.fixture().site().pages().get("/activation")));
    var launcher = fallback.expectFirst("#app").attr("data-tessera-entry");
    var pending = new ArrayList<Route>();
    var scripts = new ArrayList<Route>();
    page.route("**/*.wasm", pending::add);
    page.route("**" + launcher, scripts::add);
    session.expectError("Unable to load or verify");
    session.expectError("Failed to load resource");
    session.expectError("Loading failed for the <script>");
    session.expectError("None of the");
    session.open("/activation/");
    session.button("Start").press("Enter");
    page.waitForCondition(() -> !pending.isEmpty() && !scripts.isEmpty());
    page.keyboard().press("Enter");
    scripts.getFirst().fulfill(new Route.FulfillOptions().setStatus(503));
    var retry = session.button("Retry");
    assertThat(retry).isVisible();
    page.unrouteAll();
    assertThat(page.locator("#app--progress")).hasCSS("inline-size", "0px");
    retry.click();
    session.button("Increment").click();
    assertThat(page.getByRole(AriaRole.STATUS)).hasText("Count: 1");
    assertThat(page.locator("[data-tessera-loading]")).hasCount(0);
    Assertions.assertThat(pending).hasSize(1);
    Assertions.assertThat(scripts).hasSize(1);
  }

  @BothEngines
  @DisplayName("a host naming a view its entry lacks keeps its fallback while other hosts mount")
  void unknownViewsKeepTheFallback(Session session) {
    var page = session.page();
    session.serveEdited("/", "data-tessera-view=\"counter\"", "data-tessera-view=\"missing\"");
    session.open("/");
    session.awaitError("missing");

    session.button("Increment").click();
    assertThat(page.locator("#app").getByRole(AriaRole.STATUS)).hasText("Count: 1");
    assertThat(session.text("Counter is unavailable.")).isVisible();
  }

  @BothEngines
  @DisplayName("a host-page ID collision leaves the guide link usable while the other app starts")
  void collidingPageIdKeepsTheFallback(Session session) {
    var page = session.open("/");
    session.button("Increment").click();
    var id = Objects.requireNonNull(session.text("Count: 1").getAttribute("id"));
    session.serveEdited("/", "</body>", "<footer id='" + id + "'>Page footer</footer></body>");
    session.open("/");
    session.awaitError("cross-root-id");
    assertThat(session.text("Page footer")).isVisible();
    session.button("Second increment").click();
    assertThat(session.text("Second count: 1")).isVisible();
    assertThat(session.role(AriaRole.LINK, "Open the static guide")).isVisible();
    var notes = session.field("Notes");
    notes.fill("Keep this edit");
    session.text("Page footer").evaluate("footer => footer.remove()");
    session.button("Retry").press("Enter");
    session.button("Increment").click();
    assertThat(session.text("Count: 1")).isVisible();
    assertThat(notes).hasValue("Keep this edit");
    assertThat(session.text("Second count: 1")).isVisible();
  }
}
