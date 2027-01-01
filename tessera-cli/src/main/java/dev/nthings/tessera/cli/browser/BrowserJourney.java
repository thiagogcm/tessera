package dev.nthings.tessera.cli.browser;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.options.ColorScheme;
import com.microsoft.playwright.options.ForcedColors;
import com.microsoft.playwright.options.ReducedMotion;
import com.microsoft.playwright.options.ServiceWorkerPolicy;
import com.microsoft.playwright.options.WaitForSelectorState;
import dev.nthings.tessera.cli.browser.JourneyPlan.Preferences;
import dev.nthings.tessera.cli.browser.JourneyPlan.Step;
import dev.nthings.tessera.cli.browser.JourneyReport.Observation;
import dev.nthings.tessera.cli.protocol.JourneyLanguage;
import dev.nthings.tessera.cli.protocol.JourneyLanguage.Action;
import dev.nthings.tessera.cli.protocol.Packaged;
import dev.nthings.tessera.cli.protocol.Reply;
import dev.nthings.tessera.cli.protocol.Request;
import dev.nthings.tessera.cli.publication.ProjectSources;
import dev.nthings.tessera.cli.publication.Publications;
import dev.nthings.tessera.inspect.BrowserSource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/// One run of a prepared journey, in one browser context. Keep plan values, page text and URLs out
/// of evidence.
final class BrowserJourney {
  private final PreparedJourney journey;
  private final Request.Journey request;
  private final JourneyPlan plan;
  private final Publications.Publication content;
  private final List<Observation> steps = new ArrayList<>();
  private final JourneyNetwork network;
  private final Map<String, JourneyCheckpoint> checkpoints = new HashMap<>();
  private String engineVersion = "";
  private int index;
  private String problem = "Could not start the browser or open the local page.";

  BrowserJourney(PreparedJourney journey) {
    this.journey = journey;
    request = journey.request();
    plan = journey.plan();
    content = journey.content();
    network = new JourneyNetwork(journey.resources(), content.site().assets());
  }

  private JourneyReport report() {
    return journey.report(engineVersion, steps, network.observations());
  }

  Reply execute() {
    var options =
        new Browser.NewPageOptions()
            .setViewportSize(plan.viewport().width(), plan.viewport().height())
            .setDeviceScaleFactor(plan.density())
            .setHasTouch(plan.touches())
            .setServiceWorkers(ServiceWorkerPolicy.BLOCK);
    try (var local = LocalBrowser.open(request.engine(), content.site());
        var page = local.browser().newPage(options)) {
      engineVersion = local.browser().version();
      // Report a failed step while the page is open. Its transfer sizes are gone after closing.
      try {
        return play(local, page);
      } catch (IOException | PlaywrightException | IllegalStateException failure) {
        return failure();
      }
    } catch (Refusal refusal) {
      return refusal.reply();
    } catch (PlaywrightException failure) {
      return failure();
    }
  }

  private Reply play(LocalBrowser local, Page page) throws IOException {
    if (!request.screenshots().isEmpty()) {
      problem = "Choose a new screenshot directory with an existing parent.";
      Files.createDirectory(Path.of(request.screenshots()));
    }
    page.setDefaultTimeout(plan.timeoutMs());
    network.observe(page, local);
    emulate(page, plan.preferences());
    var pointer = new JourneyPointer(page, plan.timeoutMs());
    // Leading failures are armed before navigation, including load-activated images.
    while (index < plan.steps().size() && plan.steps().get(index).action() == Action.FAIL_ONCE) {
      var step = plan.steps().get(index++);
      network.arm(step);
      steps.add(
          new Observation(
              index, step.action().id(), step.viewport(), step.preferences(), Map.of(), Map.of()));
    }
    problem = "The starting document did not load.";
    var response = page.navigate(local.siteUrl() + journey.start().documentUri());
    if (response == null || !response.ok()) {
      return failure();
    }
    while (index < plan.steps().size()) {
      var step = plan.steps().get(index++);
      problem =
          "The "
              + step.action().id()
              + " action failed or timed out. Check its target and readiness.";
      network.begin(index);
      var measurement = perform(page, pointer, step);
      var focus = page.evaluate("() => (" + STATE + ")(document.activeElement || document.body)");
      steps.add(
          new Observation(
              index,
              step.action().id(),
              step.viewport(),
              step.preferences(),
              Objects.requireNonNull(focus),
              measurement));
      if (measurement instanceof JourneyCheckpoint.Comparison comparison
          && comparison.equal().containsValue(false)) {
        problem = comparison.describeFailure();
        return failure();
      }
    }
    if (network.unusedFailure()) {
      problem = "A simulated failure was never requested.";
      return failure();
    }
    var report = report();
    return Reply.ok(ProjectSources.describe(report, content.paths()), report.describeRun());
  }

  private Reply failure() {
    var review =
        journey
            .project()
            .command(
                "journey",
                request.route(),
                "--snapshot",
                request.id(),
                "--engine",
                request.engine(),
                "--plan",
                request.plan());
    var viewport = index == 0 ? plan.viewport() : plan.steps().get(index - 1).viewport();
    String message =
        "Journey step "
            + index
            + " on "
            + request.engine()
            + " at "
            + viewport.width()
            + "x"
            + viewport.height()
            + " in "
            + request.id()
            + ". "
            + problem
            + " Validate the plan again before using --run.";
    return new Reply(
        4,
        message,
        ProjectSources.describe(report(), content.paths()),
        new Reply.Problem("journey.failed", message, List.of(review)),
        List.of(),
        List.of(),
        List.of());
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
    locator.first().waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.ATTACHED));
    var count = locator.count();
    if (count != 1) {
      problem = "The selector matched " + count + " elements. Narrow it to one control.";
      throw new IllegalStateException(problem);
    }
    return locator;
  }

  private Locator target(Page page, Step step) {
    return unique(page, step.get("selector"));
  }

  private Object perform(Page page, JourneyPointer pointer, Step step) throws IOException {
    return switch (step.action()) {
      case FOCUS -> done(target(page, step)::focus);
      case PRESS -> done(() -> page.keyboard().press(step.get("key")));
      case ACTIVATE -> done(target(page, step)::click);
      case FILL -> done(() -> target(page, step).fill(step.get("value")));
      case SELECT -> done(() -> target(page, step).selectOption(step.get("value")));
      case DRAG -> done(() -> target(page, step).dragTo(unique(page, step.get("to"))));
      case POINTER_DOWN -> {
        problem = "The pointer did not reach the target. Check what covers it.";
        pointer.down(target(page, step), step.get("pointer").equals("touch"));
        yield Map.of("pointer", step.get("pointer"));
      }
      case POINTER_MOVE -> {
        var target = target(page, step);
        problem = "The pointer can move only to a visible target. Reveal it before the gesture.";
        yield done(() -> pointer.move(target));
      }
      case POINTER_UP -> done(pointer::up);
      case POINTER_CANCEL -> done(pointer::cancel);
      case VIEWPORT ->
          done(() -> page.setViewportSize(step.viewport().width(), step.viewport().height()));
      case RELOAD -> {
        var response = page.reload();
        if (response == null || !response.ok()) {
          throw new IllegalStateException("Reload failed");
        }
        yield Map.of();
      }
      case WAIT_VISIBLE -> done(target(page, step)::waitFor);
      case WAIT_ACCESSIBLE -> {
        AccessibilityReport.waitFor(target(page, step), step.get("role"), step.get("name"));
        yield Map.of("accessible", true);
      }
      case WAIT_DECODED -> decode(target(page, step));
      case WAIT_ENABLED -> {
        var target = target(page, step);
        page.waitForCondition(() -> target.isVisible() && target.isEnabled());
        yield Map.of();
      }
      case WAIT_TEXT -> {
        var target = target(page, step);
        page.waitForCondition(() -> target.innerText().contains(step.get("text")));
        yield Map.of();
      }
      case WAIT_STATE -> {
        var target = target(page, step);
        page.waitForCondition(() -> matches(target, step));
        yield Map.of();
      }
      case WAIT_REQUEST -> done(() -> network.await(page, step));
      case FAIL_ONCE -> done(() -> network.arm(step));
      case PREFERENCES -> done(() -> emulate(page, step.preferences()));
      case REVEAL -> done(target(page, step)::scrollIntoViewIfNeeded);
      case MEASURE -> measure(page, target(page, step));
      case CHECKPOINT -> {
        var target = target(page, step);
        problem = "The checkpoint could not read all requested properties. Check the control type.";
        checkpoints.put(step.get("name"), JourneyCheckpoint.read(index, target, step.properties()));
        yield Map.of("properties", step.properties());
      }
      case COMPARE ->
          checkpoints.get(step.get("name")).compare(target(page, step), step.properties());
    };
  }

  /// Runs an action that has nothing to measure.
  private static Object done(Runnable action) {
    action.run();
    return Map.of();
  }

  private Object decode(Locator target) {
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

  private Object measure(Page page, Locator target) throws IOException {
    target.waitFor();
    var result = new LinkedHashMap<String, Object>();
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
          .replace("/* roles */", Packaged.JSON.toJson(JourneyLanguage.ROLES));
}
