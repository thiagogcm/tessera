package dev.nthings.tessera.browser;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.microsoft.playwright.Route;
import com.microsoft.playwright.options.AriaRole;
import dev.nthings.tessera.browser.example.PublishedWeb;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("Java worker messaging")
class WorkerMessagingIT {
  private static final String FIELD = "Response times (ms)";

  @BothEngines
  @DisplayName("typing leaves the current sample running, replacement and closure terminate it")
  void replaces(Session session) {
    var page = session.open("/workers/");
    var status = page.getByRole(AriaRole.STATUS);
    var input = session.field(FIELD);
    input.fill("0 255");
    assertThat(session.text("2 readings · Median 127.5 ms")).isVisible();
    session.button("Keep refining").click();
    assertThat(status).hasText("Refining");
    var progress = page.getByText(Pattern.compile("Mean 127.5 ms"));
    assertThat(progress).isVisible();
    var first = progress.textContent();
    assertThat(page.workers()).hasSize(1);
    input.fill("7 7");
    assertThat(progress).not().hasText(first);
    assertThat(input).hasValue("7 7");
    assertThat(session.text("Estimate for previous input")).isVisible();
    assertThat(session.text("2 readings · Median 7.0 ms")).isVisible();

    session.button("Estimate").click();
    assertThat(status).hasText("Estimate ready");
    assertThat(session.text("95% interval 7–7 ms")).isVisible();
    assertThat(session.text("Mean 7.0 ms · 4096 resamples")).isVisible();
    page.waitForCondition(() -> page.workers().isEmpty());

    session.button("Keep refining").click();
    assertThat(status).hasText("Refining");
    session.button("Cancel").click();
    page.waitForCondition(() -> page.workers().isEmpty());
    assertThat(status).hasText("Cancelled");
    session.button("Keep refining").click();
    assertThat(status).hasText("Refining");
    session.button("Reset sampler").click();
    page.waitForCondition(() -> page.workers().isEmpty());
    assertThat(status).hasText("Ready");
    input.fill("3 700");
    input.blur();
    assertThat(input).hasAccessibleErrorMessage("Use whole milliseconds from 0 to 255.");
    assertThat(session.button("Estimate")).isDisabled();
    var errorBorder = input.evaluate("el => getComputedStyle(el).borderTopColor").toString();
    input.fill("3 3");
    input.blur();
    assertThat(input).not().hasAttribute("aria-invalid", "true");
    assertThat(input).not().hasCSS("border-top-color", errorBorder);
    session.button("Estimate").click();
    assertThat(session.text("95% interval 3–3 ms")).isVisible();
  }

  @BothEngines
  @DisplayName("a standalone Web Image calculates from a local file without network access")
  void calculatesOffline(Session session, @TempDir Path root) throws IOException {
    var inline =
        PublishedWeb.embeddedSampler(
            session.fixture().build(), Boolean.getBoolean("tessera.sources"));
    var file = Files.writeString(root.resolve("sample.html"), inline.html());
    var page = session.page();
    var requests = new ArrayList<String>();
    page.context()
        .onRequest(request -> {
          if (request.url().startsWith("http")) {
            requests.add(request.url());
          }
        });
    page.context().setOffline(true);
    page.navigate(file.toUri().toString());
    session.field(FIELD).fill("255 255");
    session.button("Estimate").click();
    assertThat(session.text("95% interval 255–255 ms")).isVisible();
    assertThat(session.text("Estimate ready")).isVisible();
    assertThat(requests).isEmpty();
  }

  @BothEngines
  @DisplayName("an unfinished import can be cancelled and each failure leaves the next run usable")
  void handlesFailures(Session session) {
    var page = session.page();
    var scripts = new ArrayDeque<String>();
    scripts.add("await new Promise(() => {});");
    scripts.add("throw new Error('Missing configuration');");
    scripts.add("throw Object.create(null);");
    scripts.add("self.onmessage = () => { throw new Error('Bad sample'); };");
    scripts.add("self.onmessage = () => { postMessage({}); postMessage('Late reply'); };");
    page.context()
        .route(
            "**/workers/latency-*/index.js",
            route -> {
              if (scripts.isEmpty()) {
                route.resume();
              } else {
                route.fulfill(
                    new Route.FulfillOptions()
                        .setContentType("text/javascript")
                        .setBody(scripts.remove()));
              }
            });
    session.open("/workers/");
    var status = page.getByRole(AriaRole.STATUS);
    var start = session.button("Estimate");
    start.click();
    page.waitForCondition(() -> scripts.size() == 4);
    session.button("Cancel").click();
    page.waitForCondition(() -> page.workers().isEmpty());
    assertThat(status).hasText("Cancelled");
    for (var outcome :
        List.of(
            "STARTUP – Missing configuration",
            "STARTUP – Worker initialization failed",
            "RUNTIME",
            "DECODE")) {
      start.click();
      assertThat(status).containsText(outcome);
      page.waitForCondition(() -> page.workers().isEmpty());
    }
    assertThat(session.text("Late reply")).hasCount(0);
    start.click();
    assertThat(status).hasText("Estimate ready");
  }
}
