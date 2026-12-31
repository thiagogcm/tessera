package dev.nthings.tessera.browser;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Clock;
import com.microsoft.playwright.ConsoleMessage;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.options.AriaRole;
import dev.nthings.tessera.page.CompiledPage;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import org.assertj.core.api.Assertions;

/// One test's page in one engine, in a browser context of its own.
///
/// The session records every uncaught page error, `console.error` message and Content Security
/// Policy violation. After the test, any it did not expect fails the test: a scenario that provokes
/// a failure declares it with [#expectError] or waits for it with [#awaitError].
final class Session {
  /// Firefox logs this on the page that a view transition leaves, after the transition took its
  /// snapshot of the page: https://github.com/w3c/csswg-drafts/issues/13726.
  private static final String LEFT_BY_TRANSITION =
      "InvalidStateError: Skipped ViewTransition due to document being hidden";

  private final String engine;
  private final Page page;
  private final String origin;
  private final BrowserSuite.Fixture fixture;
  private final List<String> errors = new ArrayList<>();
  private final List<String> expected = new ArrayList<>();

  Session(String engine, BrowserContext context, BrowserSuite.Fixture fixture) {
    this.engine = engine;
    // Policy violations are reported as console errors, so the session sees them.
    context.addInitScript(
        """
        document.addEventListener('securitypolicyviolation', event =>
          console.error(`CSP violation: ${event.violatedDirective} ${event.blockedURI}`));
        """);
    this.page = context.newPage();
    this.fixture = fixture;
    this.origin = fixture.server().baseUrl();
    page.onPageError(errors::add);
    page.onConsoleMessage(message -> {
      if (message.type().equals("error") && !message.text().contains(LEFT_BY_TRANSITION)) {
        errors.add(describe(message));
      }
    });
  }

  /// The text of a console error. Firefox prints a logged `Error` object as just "Error", so the
  /// message of each logged error is read from the page instead.
  private static String describe(ConsoleMessage message) {
    var text = new StringBuilder(message.text());
    for (var arg : message.args()) {
      try {
        var detail = arg.evaluate("value => value instanceof Error ? value.message : null");
        if (detail != null) {
          text.append(' ').append(detail);
        }
      } catch (PlaywrightException e) {
        // The page navigated away before the argument could be read; keep the plain text.
      }
    }
    return text.toString();
  }

  Page page() {
    return page;
  }

  /// The suite's compiled sites and their servers.
  BrowserSuite.Fixture fixture() {
    return fixture;
  }

  /// The URL of `path` on the fixture site.
  String url(String path) {
    return origin + path;
  }

  /// Navigates to `path` on the fixture site.
  Page open(String path) {
    page.navigate(url(path));
    return page;
  }

  /// Give an inline page an opaque origin under its own deployment policy.
  void openSandboxed(CompiledPage compiled) {
    var headers = new HashMap<>(compiled.headers());
    headers.computeIfPresent(
        "Content-Security-Policy", (_, policy) -> policy + "; sandbox allow-scripts");
    headers.put("Content-Type", "text/html; charset=utf-8");
    page.route(
        url("/embedded"),
        route ->
            route.fulfill(new Route.FulfillOptions().setHeaders(headers).setBody(compiled.html())));
    open("/embedded");
  }

  /// Serves the fixture page at `path` with every `target` in its body replaced by `replacement`,
  /// as a host page edited by hand would read. Call before opening the page.
  void serveEdited(String path, String target, String replacement) {
    page.route(
        url(path),
        route -> {
          var response = route.fetch();
          route.fulfill(
              new Route.FulfillOptions()
                  .setResponse(response)
                  .setBody(response.text().replace(target, replacement)));
        });
  }

  /// Opens `path` and stops the page's clock once `mounted` appears. An installed clock keeps
  /// running with real time, so a slow assertion would let extra timers fire. From here only
  /// `page.clock().runFor` moves it, and a render needs that too.
  void openWithStoppedClock(String path, Locator mounted) {
    page.clock().install(new Clock.InstallOptions().setTime(0));
    open(path);
    assertThat(mounted).isVisible();
    page.clock().pauseAt(Duration.ofMinutes(1).toMillis());
  }

  /// Holds every request that matches `pattern` until [#release].
  List<Route> hold(String pattern) {
    var held = new ArrayList<Route>();
    page.route(pattern, held::add);
    return held;
  }

  /// Waits until a request is held, then lets it and every later one through.
  void release(List<Route> held) {
    page.waitForCondition(() -> !held.isEmpty());
    page.unrouteAll();
    held.forEach(Route::resume);
  }

  /// Allows errors containing non-empty `fragment`, however many are reported.
  void expectError(String fragment) {
    if (fragment.isBlank()) {
      throw new IllegalArgumentException("Expected error fragment must not be blank");
    }
    expected.add(fragment);
  }

  /// Waits until an error containing `fragment` is reported, and allows it.
  void awaitError(String fragment) {
    expectError(fragment);
    page.waitForCondition(() -> errors.stream().anyMatch(error -> error.contains(fragment)));
  }

  /// Every error reported so far, expected or not.
  List<String> errors() {
    return List.copyOf(errors);
  }

  /// The button named exactly `name`.
  Locator button(String name) {
    return role(AriaRole.BUTTON, name);
  }

  /// The control labelled exactly `label`.
  Locator field(String label) {
    return page.getByLabel(label, new Page.GetByLabelOptions().setExact(true));
  }

  /// The element with `role` named exactly `name`.
  Locator role(AriaRole role, String name) {
    return page.getByRole(role, new Page.GetByRoleOptions().setName(name).setExact(true));
  }

  /// The dialog named exactly `name`, open or closed.
  Locator dialog(String name) {
    return page.getByRole(
        AriaRole.DIALOG,
        new Page.GetByRoleOptions().setName(name).setExact(true).setIncludeHidden(true));
  }

  /// The visible text `text`, matched exactly.
  Locator text(String text) {
    return page.getByText(text, new Page.GetByTextOptions().setExact(true));
  }

  /// Asserts the items of the list named `name`, in order.
  void assertList(String name, String... items) {
    var list = role(AriaRole.LIST, name).getByRole(AriaRole.LISTITEM);
    if (items.length == 0) {
      assertThat(list).hasCount(0);
    } else {
      assertThat(list).hasText(items);
    }
  }

  /// Asserts that the page needs no horizontal scrolling at its current width.
  void assertNoSidewaysScroll() {
    Assertions.assertThat(page.evaluate("document.documentElement.scrollWidth <= innerWidth"))
        .as("the page fits its width")
        .isEqualTo(true);
  }

  /// `[selectionStart, selectionEnd, selectionDirection]` of a text control, as a list.
  static Object selection(Locator control) {
    return control.evaluate(
        "node => [node.selectionStart, node.selectionEnd, node.selectionDirection]");
  }

  /// `[selectionStart, selectionEnd]` of a text control, as a list.
  static Object caret(Locator control) {
    return control.evaluate("node => [node.selectionStart, node.selectionEnd]");
  }

  /// Selects `start` to `end` in a focused text control, as a user's shift-arrow selection would.
  static void select(Locator control, int start, int end, String direction) {
    control.focus();
    control.evaluate(
        "(node, [start, end, direction]) => node.setSelectionRange(start, end, direction)",
        List.of(start, end, direction));
  }

  void verify() {
    var unexpected =
        errors.stream().filter(error -> expected.stream().noneMatch(error::contains)).toList();
    Assertions.assertThat(unexpected).as("unexpected page errors in %s", engine).isEmpty();
  }

  void close() {
    page.context().close();
  }
}
