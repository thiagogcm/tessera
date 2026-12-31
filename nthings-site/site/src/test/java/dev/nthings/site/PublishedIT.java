package dev.nthings.site;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.options.ReducedMotion;
import com.microsoft.playwright.options.SelectOption;
import com.sun.net.httpserver.SimpleFileServer;
import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/// Run explicitly after building the real site. No browser or network is needed by SiteTest.
class PublishedIT {
  @ParameterizedTest
  @ValueSource(strings = {"chromium", "firefox"})
  void published(String engine) {
    var server =
        SimpleFileServer.createFileServer(
            new InetSocketAddress("127.0.0.1", 0),
            Path.of("../target/site").normalize().toAbsolutePath(),
            SimpleFileServer.OutputLevel.NONE);
    server.start();
    var base = "http://127.0.0.1:" + server.getAddress().getPort();
    var errors = new ArrayList<String>();
    var downloads = new ArrayList<String>();
    try (var runtime = Playwright.create();
        var browser =
            (engine.equals("chromium") ? runtime.chromium() : runtime.firefox()).launch();
        var context =
            browser.newContext(
                new Browser.NewContextOptions()
                    .setViewportSize(390, 844)
                    .setReducedMotion(ReducedMotion.REDUCE))) {
      var page = context.newPage();
      page.onPageError(errors::add);
      page.onRequest(request -> {
        if (request.url().endsWith(".wasm")) downloads.add(request.url());
      });

      page.navigate(base + "/");
      checkAppearance(page);
      page.setViewportSize(320, 844);
      var labs = page.locator("nav a[href='/#labs']");
      labs.press("Enter");
      assertThat(page.locator("#labs")).isFocused();
      page.keyboard().press("Tab");
      assertThat(page.locator("main a[href='/projects/otlp4j/demo/']")).isFocused();
      page.keyboard().press("Enter");
      assertThat(page.locator("button#bench-state")).containsText("Run otlp4j");
      assertThat(downloads).isEmpty();
      page.locator("a[aria-label='NThings home']").click();
      // Let Firefox finish loading the destination before changing its viewport.
      page.waitForURL(base + "/");
      page.setViewportSize(390, 844);
      var week = page.locator("[data-weeks]");
      week.press("Home");
      assertThat(week).hasValue("0");
      assertThat(week.getAttribute("aria-valuetext")).contains("adf4j", "otlp4j");

      page.navigate(base + "/projects/otlp4j/transport/");
      page.keyboard().press("Tab");
      assertThat(page.getByText("Skip to content")).isFocused();
      page.keyboard().press("Enter");
      assertThat(page.locator("main")).isFocused();
      for (int width : new int[] {390, 980, 1440, 390}) {
        page.setViewportSize(width, 844);
        // ResizeObserver syncs each disclosure after the container query changes.
        assertThat(page.locator("details.index[open]")).hasCount(width == 390 ? 0 : 1);
        assertThat(page.locator("details.outline[open]")).hasCount(width == 1440 ? 1 : 0);
        var index = page.locator(".frame.indexed > .index").boundingBox();
        var contents = page.locator(".frame.indexed > .contents").boundingBox();
        var text = page.locator(".frame.indexed > .text").boundingBox();
        if (width == 390) {
          assertThat(index.y + index.height).isLessThanOrEqualTo(contents.y);
        } else {
          assertThat(index.x + index.width).isLessThan(text.x);
        }
        if (width < 1440) {
          assertThat(contents.y + contents.height).isLessThan(text.y);
        } else {
          assertThat(text.x + text.width).isLessThan(contents.x);
        }
      }
      var pager = page.locator("nav[aria-label$='documentation navigation']");
      assertThat(pager.locator("a")).hasCount(2);
      assertThat(pager.locator("a").first()).containsText("← Previous");
      assertThat(pager.locator("a").last()).containsText("Next →");
      page.keyboard().press("Control+k");
      var projectsLink = page.locator("dialog[open] a[href='/projects/']");
      assertThat(projectsLink).hasAccessibleName("Projects");
      assertThat(projectsLink).containsText("/projects/");
      page.keyboard().press("Escape");
      var outline = page.locator("details.outline");
      for (var panel : List.of(page.locator("details.index"), outline)) {
        var toggle = panel.locator("summary");
        assertThat(toggle).isVisible();
        assertThat(toggle.boundingBox().height).isGreaterThanOrEqualTo(44);
        toggle.press("Space");
        assertThat(panel.locator("a").first()).isVisible();
        toggle.press("Space");
        assertThat(panel.locator("a").first()).isHidden();
      }
      outline.locator("summary").press("Enter");
      var destination = outline.locator("a").first();
      var hash = destination.getAttribute("href");
      destination.click();
      assertThat(page.url()).endsWith(hash);
      assertThat(outline.locator("a").first()).isHidden();

      var example = page.locator("[data-example]:has(.api)").first();
      var wrap = example.locator("[data-code-wrap]");
      wrap.click();
      assertThat(wrap).hasAttribute("aria-pressed", "true");
      assertThat(example.locator(".code-line").first()).hasCSS("white-space", "pre-wrap");
      copyListing(page, example);
      example.locator(".api a").first().click();
      assertThat(page.locator("[data-types] details[open] .open:target")).isVisible();

      page.setViewportSize(1440, 900);
      var field = page.locator("[data-types] input");
      field.fill("OtlpClient flush");
      assertThat(page.locator("#OtlpClient li.match").first()).isVisible();
      assertThat(page.locator("#OtlpClient li:not(.match):visible")).hasCount(0);
      page.locator("#OtlpClient a.permalink").click();
      assertThat(field).hasValue("");
      assertThat(page.locator("#OtlpClient")).isVisible();
      field.fill("no-such-type-xyz");
      assertThat(page.locator(".filter [role=status]")).hasText("No matching types");
      page.locator(".filter button").click();
      assertThat(field).isFocused();
      assertThat(field).hasValue("");
      assertThat(page.locator("details.outline[open] a").first()).isVisible();
      assertThat(page.locator("details.index[open] a").first()).isVisible();
      page.setViewportSize(390, 844);
      assertThat(page.locator("details.outline[open], details.index[open]")).hasCount(0);
      page.setViewportSize(1440, 900);
      assertThat(downloads).isEmpty();

      int started = 0;
      for (var path : List.of("/projects/adf4j/demo/", "/projects/otlp4j/demo/", "/search/")) {
        page.navigate(base + path);
        var launcher = page.locator("button#bench-state");
        if (path.contains("adf4j")) {
          // The published Java example can be copied before starting the converter.
          copyListing(page, page.locator(".form:has(h3:text-is('Java'))"));
        }
        if (path.contains("otlp4j")) {
          assertThat(page.locator(".waterfall button:disabled")).hasCount(7);
          assertThat(page.locator(".plot svg")).isVisible();
          assertThat(page.locator(".history svg[role=img]")).hasCount(2);
          var history = page.locator(".history");
          history.locator("summary").click();
          var counts = history.locator("tbody td:first-of-type span:not([aria-hidden])");
          assertThat(counts.first()).isVisible();
          int total = counts.allTextContents().stream().mapToInt(Integer::parseInt).sum();
          assertThat(history).containsText(total + " checkouts");
          history.locator("summary").click();
        }
        assertThat(downloads).hasSize(started);
        if (path.equals("/search/")) {
          page.route(
              "**/search/index.bin", route -> route.abort(), new Page.RouteOptions().setTimes(1));
        }
        launcher.click();
        started++;
        assertThat(page.locator("#bench-state strong"))
            .hasText(
                "Java is running here",
                new com.microsoft.playwright.assertions.LocatorAssertions.HasTextOptions()
                    .setTimeout(30000));
        if (path.contains("adf4j")) inspectDocument(page);
        if (path.contains("otlp4j")) inspectTrace(page);
        if (path.equals("/search/")) {
          var query = page.locator(".field input[type=search]");
          var retry = page.getByText("Retry search");
          assertThat(retry).isVisible();
          query.fill("checkout");
          retry.click();
          assertThat(query).isFocused();
          assertThat(page.locator(".results li").first()).isVisible();
          assertThat(query).hasValue("checkout");
          query.fill("retry");
          page.locator(".samples").getByText("SpanExporter").click();
          assertThat(query).hasValue("SpanExporter");
          assertThat(page.locator(".results")).containsText("SpanExporter");
        }
      }
      assertThat(downloads).doesNotHaveDuplicates().hasSize(3);
      recoverSearch(page, base, downloads);
      page.navigate(base + "/projects/adf4j/demo/");
      var run = page.locator("button#bench-state");
      assertThat(run).isEnabled();
      run.press("Enter");
      assertThat(
              page.locator(".tabs")
                  .getByText("Java", new Locator.GetByTextOptions().setExact(true)))
          .hasAttribute("aria-pressed", "true");
      assertThat(errors).isEmpty();
    } finally {
      server.stop(0);
    }
  }

  private static void recoverSearch(Page page, String base, List<String> downloads) {
    page.setViewportSize(320, 760);
    page.route(
        "**/*.wasm",
        route ->
            route.fulfill(
                new com.microsoft.playwright.Route.FulfillOptions().setStatus(503).setBody("")),
        new Page.RouteOptions().setTimes(1));
    page.navigate(base + "/search/");
    var sample = page.locator("button#lucene-query");
    assertThat(sample).isEnabled();
    sample.press("Enter");
    var retry = page.locator("[data-tessera-load-error] button");
    assertThat(retry).isFocused();
    assertThat(page.locator(".results li").first()).isVisible();
    assertThat(page.evaluate("document.documentElement.scrollWidth <= innerWidth")).isEqualTo(true);
    retry.press("Enter");
    var query = page.locator("input#lucene-query");
    assertThat(query).isFocused();
    query.fill("SpanExporter");
    assertThat(page.locator(".results")).containsText("SpanExporter");
    assertThat(query).hasValue("SpanExporter");
    assertThat(downloads).hasSize(5);
    assertThat(downloads.get(4)).isEqualTo(downloads.get(3));
  }

  private static void copyListing(Page page, Locator listing) {
    page.evaluate(
        """
        () => {
          window.writes = [];
          Object.defineProperty(navigator, "clipboard", {
            configurable: true,
            value: { writeText: async text => { window.writes.push(text); } }
          });
        }
        """);
    listing.locator("button[data-tessera-copy]").press("Enter");
    assertThat(listing.locator("[aria-live=polite]")).hasText("Copied");
    var expected = String.join("\n", listing.locator(".code-line").allTextContents());
    assertThat(expected).isNotBlank();
    assertThat(page.evaluate("window.writes")).isEqualTo(List.of(expected));
  }

  private static void inspectDocument(Page page) {
    page.setViewportSize(390, 844);
    var java =
        page.locator(".tabs").getByText("Java", new Locator.GetByTextOptions().setExact(true));
    java.click();
    page.locator(".modes").getByText("ADF JSON").click();
    var editor = page.locator("textarea[aria-label='ADF JSON']");
    var sample = editor.inputValue();
    editor.fill("{");
    assertThat(editor).hasAttribute("aria-invalid", "true");
    assertThat(page.locator("#" + editor.getAttribute("aria-errormessage") + " li").first())
        .isVisible();
    editor.fill(sample);
    assertThat(editor).not().hasAttribute("aria-invalid", "true");
    assertThat(java).hasAttribute("aria-pressed", "true");
    page.setViewportSize(320, 844);
    var output = page.locator(".form.open");
    copyListing(page, output);
    page.evaluate(
        "() => { navigator.clipboard.writeText = async () => { throw new Error('Denied'); }; }");
    output.locator("button[aria-label='Copy Java']").click();
    assertThat(output.locator("[aria-live=polite]")).hasText("Copy failed");
    // A delayed clipboard completion belongs to the selected block and format.
    page.evaluate(
        """
        () => Object.defineProperty(navigator, "clipboard", {
          configurable: true,
          value: {writeText: () => new Promise(resolve => window.finishCopy = resolve)}
        }) && true
        """);
    output.locator("button[aria-label='Copy Java']").click();
    page.locator(".tabs").getByText("Markdown").click();
    page.evaluate("() => window.finishCopy()");
    java.click();
    assertThat(output.locator("button")).hasAccessibleName("Copy Java");
    assertThat(output.locator("[aria-live=polite]")).isEmpty();
    page.setViewportSize(1440, 900);
  }

  private static void inspectDelayedPayment(Page page) {
    var exact = new Page.GetByTextOptions().setExact(true);
    var trace = page.locator(".trace");
    var backend = page.locator("[aria-label='Backend'][role=group]");
    page.getByText("None", exact).first().click();
    backend.getByText("Delay payment").click();
    page.getByText("A declined card", exact).click();
    assertThat(trace).containsText("5 of 7 spans delivered");
    var rows = trace.locator(".waterfall");
    assertThat(rows.locator("button")).hasCount(7);
    var waiting = rows.getByText("payment · pending");
    assertThat(waiting).hasCount(2);
    trace.locator(".waterfall").getByText("authorize card").click();
    page.getByText("OTLP bytes", exact).click();
    assertThat(trace).containsText("This span has not reached the backend yet.");

    // Inspect the stock call while payment is still in flight.
    trace.locator(".waterfall").getByText("SELECT stock FOR UPDATE").click();
    var start = trace.locator("[aria-label='Start of visible range']");
    var end = trace.locator("[aria-label='End of visible range']");
    trace.locator("svg[aria-label='Full trace overview']").press("=");
    assertThat(start).not().hasValue("0");
    var left = start.inputValue();
    var right = end.inputValue();
    var bytes = trace.locator(".bytes");
    var size = trace.locator(".transport");
    assertThat(size).containsText("5 delivered spans");
    assertThat(size).containsText(Pattern.compile("[0-9]+ B gzip"));
    var before = size.locator("strong").textContent();
    var offset = bytes.evaluate("node => {node.scrollTop = 240; return node.scrollTop}");
    assertThat(((Number) offset).intValue()).isPositive();

    backend.getByText("Up", new Locator.GetByTextOptions().setExact(true)).press("Enter");
    assertThat(trace).containsText("7 of 7 spans delivered");
    assertThat(waiting).hasCount(0);
    assertThat(size).containsText("7 delivered spans");
    assertThat(size).containsText(Pattern.compile("[0-9]+ B gzip"));
    assertThat(size.locator("strong")).not().hasText(before);
    assertThat(trace.locator("h4")).hasText("SELECT stock FOR UPDATE");
    assertThat(start).hasValue(left);
    assertThat(end).hasValue(right);
    assertThat(bytes.evaluate("node => node.scrollTop")).isEqualTo(offset);

    trace.locator(".waterfall").getByText("authorize card").click();
    assertThat(bytes).containsText("bank.example");
    page.getByText("Attributes", exact).click();
    page.getByText("Reset range", exact).click();
  }

  private static void inspectTrace(Page page) {
    var exact = new Page.GetByTextOptions().setExact(true);
    inspectDelayedPayment(page);
    page.getByText("checkout → payment", exact).click();
    var selected = page.locator(".trace h4");
    assertThat(selected).hasText("POST /charge");
    page.locator(".waterfall").getByText("authorize card").click();
    assertThat(selected).hasText("authorize card");
    // Exploring the other service should leave the selected span and its inspector pinned.
    var stock = page.getByText("checkout → stock", exact);
    stock.focus();
    assertThat(page.locator(".plot [role=tooltip]:visible")).containsText("POST /reserve");
    assertThat(page.locator(".waterfall button[data-preview]")).containsText("POST /reserve");
    assertThat(page.locator(".waterfall button[aria-current]")).containsText("authorize card");
    assertThat(selected).hasText("authorize card");
    stock.press("Escape");
    assertThat(page.locator(".plot [role=tooltip]:visible")).hasCount(0);
    var start = page.locator("[aria-label='Start of visible range']");
    var end = page.locator("[aria-label='End of visible range']");
    var full = end.inputValue();
    var ruler = page.locator("svg[aria-label='Full trace overview']");
    ruler.press("=");
    assertThat(start).not().hasValue("0");
    var zoomedStart = Long.parseLong(start.inputValue());
    ruler.press("ArrowRight");
    page.waitForFunction(
        "previous => +document.querySelector('.plot input[type=range]').value > previous",
        zoomedStart);
    ruler.press("Home");
    assertThat(start).hasValue("0");
    assertThat(start).hasAttribute("aria-valuetext", "0 ms");
    assertThat(end).hasValue(full);
    assertThat(selected).hasText("authorize card");
    ruler.scrollIntoViewIfNeeded();
    var box = ruler.boundingBox();
    var y = box.y + box.height / 2;
    var mouse = page.mouse();
    // A tap on the root and a slight wobble on the last span are selections, not zooms.
    var mid = box.x + box.width / 2;
    mouse.click(mid, box.y + box.height / 14);
    assertThat(selected).hasText("POST /checkout");
    var last = ruler.locator("rect").last().boundingBox();
    var center = last.x + last.width / 2;
    mouse.move(center, last.y + last.height / 2);
    mouse.down();
    mouse.move(center + 1, last.y + last.height / 2);
    mouse.up();
    assertThat(selected).hasText("authorize card");
    assertThat(end).hasValue(full);
    mouse.move(box.x + box.width * .75, y);
    mouse.down();
    mouse.move(box.x + box.width * .25, y);
    awaitBrushPreview(page);
    assertThat(start).hasValue("0");
    page.keyboard().press("Escape");
    mouse.up();
    assertThat(start).hasValue("0");
    assertThat(end).hasValue(full);

    // Release beyond the SVG. The committed range starts at zero and keeps the selection.
    mouse.move(box.x + box.width * .04, y);
    mouse.down();
    mouse.move(box.x - 8, y);
    mouse.up();
    assertThat(page.locator(".plot")).containsText("Outside the visible range");
    assertThat(start).hasValue("0");
    assertThat(selected).hasText("authorize card");
    page.getByText("Zoom to span", exact).click();
    assertThat(page.locator(".plot")).not().containsText("Outside the visible range");
    page.getByText("Reset range", exact).click();
    assertThat(end).hasValue(full);
    start.press("ArrowRight");
    assertThat(start).not().hasValue("0");
    page.getByText("Parent · POST /charge", exact).click();
    assertThat(selected).hasText("POST /charge");
    page.getByText("OTLP bytes", exact).click();
    assertThat(page.locator(".trace .bytes table")).isVisible();
    page.locator(".waterfall button").last().hover();
    assertThat(page.locator(".waterfall button[data-preview]")).containsText("authorize card");
    assertThat(selected).hasText("POST /charge");
    assertThat(page.locator(".trace .bytes table")).isVisible();
    assertThat(page.locator(".read-position")).hasCSS("animation-name", "none");
    page.getByText("Attributes", exact).click();
    page.setViewportSize(390, 844);
    assertThat(page.evaluate("document.documentElement.scrollWidth <= innerWidth")).isEqualTo(true);
    // Replacing the keyed trace during capture must retire its frame and pending range.
    ruler.scrollIntoViewIfNeeded();
    box = ruler.boundingBox();
    mouse.move(box.x + box.width * .25, box.y + 10);
    mouse.down();
    mouse.move(box.x + box.width * .75, box.y + 10);
    awaitBrushPreview(page);
    page.getByText("A health probe", exact).dispatchEvent("click");
    assertThat(page.locator(".waterfall button")).hasCount(1);
    mouse.up();
    assertThat(page.locator(".plot svg + [aria-hidden=true]")).not().isVisible();
    assertThat(start).hasValue("0");
    page.setViewportSize(1440, 900);
    inspectCheckouts(page);
    page.locator(".work .list button").first().press("Enter");
    assertThat(page.locator(".trace")).isFocused();
  }

  private static void inspectCheckouts(Page page) {
    var exact = new Page.GetByTextOptions().setExact(true);
    var history = page.locator(".history");
    var latency = history.locator("svg[aria-label='Checkout latency']");
    var rate = history.locator("svg[aria-label='Checkouts per second']");
    page.getByText("A slow one", exact).click();
    assertThat(page.locator(".trace")).containsText("7 of 7 spans delivered");
    page.getByText("A health probe", exact).click();
    assertThat(page.locator(".waterfall button")).hasCount(1);
    history.scrollIntoViewIfNeeded();
    page.waitForFunction(
        "() => /peak [1-9]\\d{3} ms/.test(document.querySelector('.history').textContent)");
    page.getByText("Pause history", exact).click();
    page.getByText("Show samples", exact).click();
    var times = history.locator("tbody button");
    assertThat(times.first()).isVisible();
    var first = Pattern.compile("^" + times.last().textContent() + " ·");
    var newest = times.first().textContent();
    var last = Pattern.compile("^" + newest + " ·");
    latency.press("Home");
    assertThat(latency).hasAttribute("aria-valuetext", first);
    assertThat(rate).hasAttribute("aria-valuetext", first);
    assertThat(times.last()).hasAttribute("aria-current", "true");
    assertThat(history.locator("[role=tooltip]:visible")).containsText(times.last().textContent());
    rate.press("End");
    assertThat(latency).hasAttribute("aria-valuetext", last);
    assertThat(rate).hasAttribute("aria-valuetext", last);
    times.first().press("End");
    assertThat(times.last()).isFocused();
    assertThat(rate).hasAttribute("aria-valuetext", first);
    times.last().press("Home");
    assertThat(times.first()).isFocused();
    assertThat(latency).hasAttribute("aria-valuetext", last);
    page.getByText("Open slowest checkout", exact).click();
    assertThat(page.locator(".trace")).isFocused();
    assertThat(page.locator(".trace h3")).hasText("POST /checkout");
    assertThat(page.locator(".waterfall")).containsText("SELECT stock FOR UPDATE");
    page.getByText("15 seconds", exact).click();
    assertThat(latency).hasAttribute("aria-valuemax", "14");
    assertThat(rate).hasAttribute("aria-valuemax", "14");
    assertThat(history).containsText("Previous period");
    assertThat(history).containsText("p95");
    var from = history.locator("input[aria-label='From UTC']");
    var start = Integer.parseInt(from.inputValue());
    page.getByText("Earlier 5 s", exact).press("Enter");
    assertThat(from).hasValue(Integer.toString(start - 5));
    assertThat(rate).hasAttribute("aria-valuemax", "14");
    var later = page.getByText("Later 5 s", exact);
    later.press("Space");
    assertThat(from).hasValue(Integer.toString(start));
    assertThat(later).isFocused();
    from.press("ArrowLeft");
    assertThat(rate).hasAttribute("aria-valuemax", "15");
    assertThat(latency).hasAttribute("aria-valuemax", "15");
    var overview = history.locator("svg[aria-label='Checkout range']");
    overview.press("Home");
    assertThat(rate).hasAttribute("aria-valuemax", "59");
    assertThat(history).not().containsText("Previous period");
    // Include the newest checkout, then open it from the table on a narrow display.
    page.setViewportSize(390, 844);
    overview.scrollIntoViewIfNeeded();
    var box = overview.boundingBox();
    var mouse = page.mouse();
    mouse.move(box.x + box.width * .7, box.y + 12);
    mouse.down();
    mouse.move(box.x + box.width + 5, box.y + 12);
    mouse.up();
    assertThat(history).containsText("Previous period");
    assertThat(page.evaluate("document.documentElement.scrollWidth <= innerWidth")).isEqualTo(true);
    // A later row can represent only the previous period. Open the checkout we measured.
    times.filter(new Locator.FilterOptions().setHasText(newest)).click();
    assertThat(page.locator(".trace")).isFocused();
    assertThat(page.locator(".waterfall")).containsText("SELECT stock FOR UPDATE");
    assertThat(rate).hasAttribute("aria-valuetext", last);
    rate.press("Enter");
    assertThat(page.locator(".trace")).isFocused();
    page.setViewportSize(1440, 900);
    page.getByText("Hide samples", exact).click();
    page.getByText("Follow latest", exact).click();
    assertThat(latency).hasAttribute("aria-valuemax", "59");
    assertThat(page.locator(".trace h3")).hasText("POST /checkout");

    // Look for a payment failure even when a slower stock request is in the same history.
    page.getByText("A declined card", exact).click();
    assertThat(page.locator(".trace .story")).containsText("because it has an error");
    page.getByText("A slow one", exact).click();
    assertThat(page.locator(".trace .story")).containsText("because it took a second or longer");
    history.scrollIntoViewIfNeeded();
    var service = history.locator("select[aria-label='Slowest downstream service']");
    var outcome = history.locator("select[aria-label='Outcome']");
    var band = history.locator("select[aria-label='Latency']");
    var matching = history.locator("select[aria-label='Matching checkout']");
    service.selectOption("payment");
    outcome.selectOption("error");
    assertThat(matching.locator("option:checked")).containsText("payment · error");
    band.selectOption(new SelectOption().setLabel("≥1000 ms"));
    assertThat(history).containsText("no matches");
    assertThat(matching).hasCount(0);
    assertThat(page.getByText("Open slowest checkout", exact)).isDisabled();
    band.selectOption("");
    page.getByText("Open trace", exact).press("Enter");
    assertThat(page.locator(".trace")).isFocused();
    assertThat(page.locator(".trace .story")).containsText("because it has an error");
    page.getByText("Back to checkout history", exact).press("Enter");
    assertThat(matching).isFocused();
    page.getByText("Clear filters", exact).click();
    assertThat(service).hasValue("");
    assertThat(outcome).hasValue("");
    assertThat(band).hasValue("");
    service.selectOption("stock");
    band.selectOption(new SelectOption().setLabel("≥1000 ms"));
    latency.press("End");
    assertThat(matching.locator("option:checked")).containsText("stock · success");
    latency.press("Enter");
    assertThat(page.locator(".trace .story")).containsText("because it took a second or longer");
    page.getByText("Back to checkout history", exact).press("Enter");
    assertThat(latency).isFocused();
    inspectOperations(page);
  }

  private static void inspectOperations(Page page) {
    var report = page.locator(".rates table");
    var errors = report.locator("thead button:has-text('Errors')");
    var payments = report.locator("tbody tr:has-text('/charge')");
    payments.locator("summary").press("Enter");
    assertThat(payments.locator("li").first()).containsText("call");
    errors.press("Enter");
    assertThat(report.locator("[aria-sort=ascending]")).containsText("Errors");
    // The health probe has no errors. A declined payment does, even after sampling.
    assertThat(report.locator("tbody tr").first().locator("td").nth(1))
        .containsText(Pattern.compile("(^|\\s)0$"));
    page.setViewportSize(390, 844);
    errors.press("Space");
    assertThat(report.locator("[aria-sort=descending]")).containsText("Errors");
    assertThat(errors).isFocused();
    assertThat(report.locator("tbody tr").first().locator("td").nth(1))
        .containsText(Pattern.compile("[1-9]"));
    assertThat(payments.locator("li").first()).isVisible();
    assertThat(page.evaluate("document.documentElement.scrollWidth <= innerWidth")).isEqualTo(true);
    page.setViewportSize(1440, 900);
  }

  private static void awaitBrushPreview(Page page) {
    page.waitForFunction(
        """
        () => {
          const ruler = document.querySelector('.plot svg');
          return ruler.nextElementSibling.getBoundingClientRect().width > ruler.getBoundingClientRect().width * .4;
        }
        """);
  }

  private static void checkAppearance(Page page) {
    var theme = page.locator(".mast tessera-color-scheme button");
    var motion = page.locator(".motion");
    var light = page.locator(".sky");
    var playback = "el => [...new Set(el.getAnimations({subtree: true}).map(a => a.playState))]";
    assertThat(light.evaluate(playback)).isEqualTo(List.of());
    assertThat(motion).isHidden();
    var canvas = "getComputedStyle(document.body).backgroundColor";
    var night = page.evaluate(canvas);
    theme.press("Enter");
    assertThat(theme).hasAccessibleName("Switch to dark mode");
    assertThat(page.evaluate(canvas)).isNotEqualTo(night);
    page.reload();
    assertThat(theme).hasAccessibleName("Switch to dark mode");
    theme.click();
    assertThat(page.evaluate(canvas)).isEqualTo(night);
    page.emulateMedia(new Page.EmulateMediaOptions().setReducedMotion(ReducedMotion.NO_PREFERENCE));
    assertThat(motion).isVisible();
    assertThat(light.evaluate(playback)).isEqualTo(List.of("running"));
    motion.press("Space");
    assertThat(motion).hasAccessibleName("Play aurora");
    assertThat(light.evaluate(playback)).isEqualTo(List.of("paused"));
    page.reload();
    assertThat(motion).hasAccessibleName("Play aurora");
    assertThat(light.evaluate(playback)).isEqualTo(List.of("paused"));
    motion.click();
    assertThat(motion).hasAccessibleName("Pause aurora");
    assertThat(light.evaluate(playback)).isEqualTo(List.of("running"));
    page.emulateMedia(new Page.EmulateMediaOptions().setReducedMotion(ReducedMotion.REDUCE));
    assertThat(motion).isHidden();
  }
}
