package dev.nthings.tessera.cli.worker;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.options.ColorScheme;
import com.microsoft.playwright.options.ForcedColors;
import com.microsoft.playwright.options.ReducedMotion;
import dev.nthings.tessera.cli.reply.Packaged;
import dev.nthings.tessera.cli.reply.Reply;
import dev.nthings.tessera.cli.worker.JourneyPlan.Action;
import dev.nthings.tessera.cli.worker.JourneyPlan.Preferences;
import dev.nthings.tessera.cli.worker.JourneyPlan.Step;
import dev.nthings.tessera.document.PageAddress;
import dev.nthings.tessera.inspect.BrowserSource;
import dev.nthings.tessera.publish.SitePreviewServer;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/// One local publication, one browser context. Keep plan values, page text and URLs out of
/// evidence.
final class BrowserJourney {
  private record Network(
      int step, String resource, int status, boolean simulated, boolean failed) {}

  private record Completion(String path, int status) {}

  private record Observation(
      int step, String action, Preferences preferences, Object focus, Object measurement) {}

  private record Capture(
      int step,
      String publication,
      String engine,
      String engineVersion,
      int width,
      int height,
      double density,
      Preferences preferences) {}

  private record Report(
      Publications.Snapshot snapshot,
      String engine,
      String engineVersion,
      int width,
      int height,
      double density,
      Preferences preferences,
      int timeoutMs,
      List<String> actions,
      List<Observation> steps,
      List<Network> network) {}

  private final Request.Journey request;
  private final JourneyPlan plan;
  private final PreviewSnapshot.Contents content;
  private final List<List<String>> review;
  private final List<Observation> steps = new ArrayList<>();
  private final List<Network> network = new ArrayList<>();
  private final List<Completion> completed = new ArrayList<>();
  private final List<Step> failures = new ArrayList<>();
  private final Map<String, JourneyCheckpoint> checkpoints = new HashMap<>();
  private String engineVersion = "";
  private int index;
  private String problem = "Could not start the browser or open the local page.";

  private BrowserJourney(
      String target, Request.Journey request, JourneyPlan plan, PreviewSnapshot.Contents content) {
    this.request = request;
    this.plan = plan;
    this.content = content;
    var command =
        new ArrayList<>(
            Reply.command(
                "journey",
                request.route(),
                "--snapshot",
                request.id(),
                "--engine",
                request.engine(),
                "--plan",
                request.plan(),
                "--project",
                Path.of("").toAbsolutePath().toString()));
    if (!target.isEmpty()) {
      command.addAll(List.of("--target", target));
    }
    review = List.of(List.copyOf(command));
  }

  private Report report() {
    return new Report(
        new Publications.Snapshot(request.id(), Objects.requireNonNull(content.publication())),
        request.engine(),
        engineVersion,
        plan.width(),
        plan.height(),
        plan.density(),
        plan.preferences(),
        plan.timeoutMs(),
        plan.steps().stream().map(s -> s.action().id).toList(),
        steps,
        network);
  }

  static Reply run(String target, Request.Journey request) {
    var root = Path.of("").toAbsolutePath();
    JourneyPlan plan;
    PageAddress address;
    try {
      plan = JourneyPlan.read(Path.of(request.plan()));
    } catch (IOException e) {
      return Reply.usage("Cannot read the journey file. Check --plan.");
    } catch (IllegalArgumentException invalid) {
      return Reply.usage(invalid.getMessage());
    }
    try {
      if (request.route().contains("?")
          || request.route().contains("#")
          || request.route().startsWith("//")) {
        return Reply.usage("Choose a local route without a query or fragment.");
      }
      address = PageAddress.of(request.route());
    } catch (IllegalArgumentException invalid) {
      return Reply.usage("Choose a valid local route.");
    }
    PreviewSnapshot.Contents content;
    try {
      content = Publications.load(root, target, request.id(), "");
    } catch (IOException | RuntimeException missing) {
      return Publications.unavailable(root, target, request.id());
    }
    if (!content.site().pages().containsKey(address.routePath())) {
      return Reply.fail(
          3,
          "route.notFound",
          "Choose a route in the prepared publication.",
          List.of(Reply.command("api", "journey")));
    }
    var journey = new BrowserJourney(target, request, plan, content);
    if (!request.run()) {
      var report = journey.report();
      return Reply.ok(
          report,
          report.snapshot().describe()
              + "\nValidated "
              + report.actions()
              + ". Review the plan and pass --run to execute.");
    }
    return journey.execute(address.documentUri().toString());
  }

  private Reply execute(String route) {
    var options =
        new Browser.NewPageOptions()
            .setViewportSize(plan.width(), plan.height())
            .setDeviceScaleFactor(plan.density())
            .setServiceWorkers(com.microsoft.playwright.options.ServiceWorkerPolicy.BLOCK);
    try (var playwright =
            Playwright.create(
                new Playwright.CreateOptions()
                    .setEnv(Map.of("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1")));
        var browser =
            (request.engine().equals("chromium") ? playwright.chromium() : playwright.firefox())
                .launch();
        var server = SitePreviewServer.start(content.site(), 0);
        var page = browser.newPage(options)) {
      engineVersion = browser.version();
      if (!request.screenshots().isEmpty()) {
        problem = "Choose a new screenshot directory with an existing parent.";
        Files.createDirectory(Path.of(request.screenshots()));
      }
      page.setDefaultTimeout(plan.timeoutMs());
      var origin = server.baseUrl();
      observeNetwork(page, origin);
      emulate(page, plan.preferences());
      // Leading failures are armed before navigation, including load-activated images.
      while (index < plan.steps().size() && plan.steps().get(index).action() == Action.FAIL_ONCE) {
        var step = plan.steps().get(index++);
        failures.add(step);
        steps.add(new Observation(index, step.action().id, step.preferences(), Map.of(), Map.of()));
      }
      problem = "The starting document did not load.";
      var response = page.navigate(origin + route);
      if (response == null || !response.ok()) {
        return failure();
      }
      while (index < plan.steps().size()) {
        var step = plan.steps().get(index++);
        problem =
            "The "
                + step.action().id
                + " action failed or timed out. Check its target and readiness.";
        var measurement = perform(page, step);
        var focus = page.evaluate("() => (" + STATE + ")(document.activeElement || document.body)");
        steps.add(
            new Observation(
                index,
                step.action().id,
                step.preferences(),
                Objects.requireNonNull(focus),
                measurement));
        if (measurement instanceof JourneyCheckpoint.Comparison comparison
            && comparison.equal().containsValue(false)) {
          problem = comparison.describeFailure();
          return failure();
        }
      }
      if (!failures.isEmpty()) {
        problem = "A simulated failure was never requested.";
        return failure();
      }
      var report = report();
      var text = new StringBuilder(report.snapshot().describe());
      text.append("\n")
          .append(report.engine())
          .append(" ")
          .append(engineVersion)
          .append(" ")
          .append(plan.width())
          .append("x")
          .append(plan.height())
          .append(" @")
          .append(plan.density());
      for (var step : steps) {
        text.append("\n")
            .append(step.step())
            .append(" ")
            .append(step.action())
            .append(" focus ")
            .append(step.focus())
            .append(" ")
            .append(step.measurement());
      }
      for (var resource : network) {
        text.append("\n").append(resource);
      }
      return Reply.ok(ProjectSources.describe(report, content.paths()), text.toString());
    } catch (IOException | PlaywrightException | IllegalStateException failure) {
      return failure();
    }
  }

  private Reply failure() {
    String message =
        "Journey step "
            + index
            + " on "
            + request.engine()
            + " at "
            + plan.width()
            + "x"
            + plan.height()
            + " in "
            + request.id()
            + ". "
            + problem
            + " Validate the plan again before using --run.";
    return new Reply(
        4,
        message,
        ProjectSources.describe(report(), content.paths()),
        new Reply.Problem("journey.failed", message, review),
        List.of(),
        List.of(),
        List.of());
  }

  private void observeNetwork(Page page, String origin) {
    page.route(
        "**/*",
        route -> {
          String url = route.request().url();
          if (!url.startsWith(origin + "/")) {
            route.abort();
            return;
          }
          var path = URI.create(url).getRawPath();
          for (var step : List.copyOf(failures)) {
            if (path.equals(step.get("path"))) {
              failures.remove(step);
              simulated.put(route.request(), step.status());
              route.fulfill(new Route.FulfillOptions().setStatus(step.status()).setBody(""));
              return;
            }
          }
          route.resume();
        });
    page.onRequestFinished(request -> {
      var response = request.response();
      if (response != null) {
        record(request, response.status(), origin);
      }
    });
    page.onRequestFailed(request -> record(request, 0, origin));
  }

  // Browsers may reject an integrity-protected response before Playwright sees its headers.
  private final Map<com.microsoft.playwright.Request, Integer> simulated =
      new java.util.HashMap<>();

  private void record(com.microsoft.playwright.Request req, int status, String origin) {
    if (!req.url().startsWith(origin + "/")) {
      return;
    }
    var path = URI.create(req.url()).getRawPath();
    var injected = simulated.remove(req);
    var code = injected == null ? status : injected;
    completed.add(new Completion(path, code));
    var kind = path.endsWith(".wasm") ? "wasm" : req.resourceType();
    network.add(new Network(index, kind, code, injected != null, status == 0));
  }

  private static void emulate(Page page, Preferences settings) {
    page.emulateMedia(
        new Page.EmulateMediaOptions()
            .setColorScheme(settings.scheme().equals("dark") ? ColorScheme.DARK : ColorScheme.LIGHT)
            .setReducedMotion(
                settings.motion().equals("reduce")
                    ? ReducedMotion.REDUCE
                    : ReducedMotion.NO_PREFERENCE)
            .setForcedColors(
                settings.forcedColors().equals("active")
                    ? ForcedColors.ACTIVE
                    : ForcedColors.NONE));
  }

  private Locator unique(Page page, String selector) {
    var locator = page.locator("css=" + selector);
    locator
        .first()
        .waitFor(
            new Locator.WaitForOptions()
                .setState(com.microsoft.playwright.options.WaitForSelectorState.ATTACHED));
    var count = locator.count();
    if (count != 1) {
      problem = "The selector matched " + count + " elements. Narrow it to one control.";
      throw new IllegalStateException(problem);
    }
    return locator;
  }

  private Object perform(Page page, Step step) throws IOException {
    switch (step.action()) {
      case PRESS -> page.keyboard().press(step.get("key"));
      case RELOAD -> {
        var response = page.reload();
        if (response == null || !response.ok()) {
          throw new IllegalStateException("Reload failed");
        }
      }
      case FAIL_ONCE -> failures.add(step);
      case PREFERENCES -> emulate(page, step.preferences());
      case WAIT_REQUEST -> {
        var wanted = new Completion(step.get("path"), step.status());
        page.waitForCondition(() -> completed.contains(wanted));
        completed.remove(wanted);
      }
      default -> {
        var target = unique(page, step.get("selector"));
        switch (step.action()) {
          case ACTIVATE -> target.click();
          case FOCUS -> target.focus();
          case FILL -> target.fill(step.get("value"));
          case SELECT -> target.selectOption(step.get("value"));
          case DRAG -> target.dragTo(unique(page, step.get("to")));
          case WAIT_VISIBLE -> target.waitFor();
          case WAIT_ENABLED ->
              page.waitForCondition(() -> target.isVisible() && target.isEnabled());
          case WAIT_TEXT ->
              page.waitForCondition(() -> target.innerText().contains(step.get("text")));
          case WAIT_STATE -> page.waitForCondition(() -> matches(target, step));
          case WAIT_ACCESSIBLE -> {
            AccessibilityReport.waitFor(target, step.get("role"), step.get("name"));
            return Map.of("accessible", true);
          }
          case WAIT_DECODED -> {
            problem = "The image did not decode. Check its source and reveal lazy images first.";
            return target.evaluate(
                """
                (e, timeout) => new Promise((resolve, reject) => {
                  if (!(e instanceof HTMLImageElement)) return reject();
                  const timer = setTimeout(reject, timeout);
                  e.decode().then(() => resolve({
                    decoded: true, naturalWidth: e.naturalWidth, naturalHeight: e.naturalHeight
                  }), reject).finally(() => clearTimeout(timer));
                })
                """,
                plan.timeoutMs());
          }
          case REVEAL -> target.scrollIntoViewIfNeeded();
          case CHECKPOINT -> {
            problem =
                "The checkpoint could not read all requested properties. Check the control type.";
            var checkpoint = JourneyCheckpoint.read(index, target, step.properties());
            checkpoints.put(step.get("name"), checkpoint);
            return Map.of("properties", step.properties());
          }
          case COMPARE -> {
            return checkpoints.get(step.get("name")).compare(target, step.properties());
          }
          case MEASURE -> {
            target.waitFor();
            var result = new LinkedHashMap<String, Object>();
            result.put(
                "capture",
                new Capture(
                    index,
                    request.id(),
                    request.engine(),
                    engineVersion,
                    plan.width(),
                    plan.height(),
                    plan.density(),
                    step.preferences()));
            result.put("control", target.evaluate(STATE));
            LayoutReport.viewport(target, plan.timeoutMs())
                .forEach((key, value) -> result.put(key.toString(), value));
            result.put("origin", origin(target));
            if (!request.screenshots().isEmpty()) {
              String name = "step-" + index + ".png";
              Files.write(
                  Path.of(request.screenshots()).resolve(name),
                  page.screenshot(),
                  StandardOpenOption.CREATE_NEW);
              result.put("screenshot", name);
            }
            return result;
          }
          default -> throw new IllegalStateException("Unsupported action");
        }
      }
    }
    return Map.of();
  }

  private boolean matches(Locator target, Step step) {
    var key = step.get("state");
    if (key.equals("inViewport")) {
      var visible = LayoutReport.viewport(target, plan.timeoutMs()).get(key);
      return step.get("value").equals(String.valueOf(visible));
    }
    return target.evaluate(STATE) instanceof Map<?, ?> state
        && state.containsKey(key)
        && step.get("value").equals(String.valueOf(state.get(key)));
  }

  private static BrowserSource origin(Locator target) {
    // An untracked child's context can include an arbitrary ancestor ID.
    return BrowserSource.from(
        target.evaluate(
            """
            e => {
              const read = /* source */;
              const result = read(e);
              if (result.context) result.context.element = result.context.element.split('#')[0];
              return result;
            }
            """
                .replace("/* source */", BrowserSource.script())));
  }

  // Never serialize field values, inner text, links or arbitrary attributes.
  static final String STATE =
      """
      e => {
        const roles = /* roles */;
        const role = e.getAttribute('role');
        const state = {tag:e.localName, role:roles.includes(role) ? role : null,
          ordinal:Array.from(document.getElementsByTagName(e.localName)).indexOf(e)+1,
          focused:e===document.activeElement, focusVisible:e.matches(':focus-visible'),
          scrolled:e.scrollLeft!==0 || e.scrollTop!==0,
          disabled:e.matches(':disabled') || e.getAttribute('aria-disabled')==='true'};
        for (const key of ['expanded','pressed','checked','selected','current','sort','busy']) {
          const value=e.getAttribute('aria-'+key);
          if (['true','false','mixed','undefined','page','step','location','date','time',
               'ascending','descending','other','none'].includes(value)) state[key]=value;
        }
        if(e.matches('input[type=checkbox],input[type=radio]')) state.checked=e.checked;
        if(e.matches('option')) state.selected=e.selected;
        if(e.matches('details,dialog')) state.open=e.open;
        if(e.hasAttribute('popover')) state.open=e.matches(':popover-open');
        if(e.matches('details > summary')) state.expanded=e.parentElement.open;
        return state;
      }
      """
          .replace("/* roles */", Packaged.JSON.toJson(AccessibilityReport.ROLES));
}
