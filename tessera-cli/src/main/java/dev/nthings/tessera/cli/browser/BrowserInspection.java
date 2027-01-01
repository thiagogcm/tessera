package dev.nthings.tessera.cli.browser;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.TimeoutError;
import com.microsoft.playwright.options.ReducedMotion;
import com.microsoft.playwright.options.WaitForSelectorState;
import dev.nthings.tessera.cli.protocol.Project;
import dev.nthings.tessera.cli.protocol.Reply;
import dev.nthings.tessera.cli.protocol.Request.Inspection;
import dev.nthings.tessera.cli.protocol.Request.Measure;
import dev.nthings.tessera.cli.publication.ProjectSources;
import dev.nthings.tessera.cli.publication.Publications;
import dev.nthings.tessera.diagnostic.StyleReport;
import dev.nthings.tessera.document.PageAddress;
import dev.nthings.tessera.inspect.BrowserStyleReport;
import dev.nthings.tessera.site.CompiledSite;
import java.io.File;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/// One measurement of a published route, repeated at each requested width. Only the project worker
/// for an explicit inspection has Playwright on its classpath.
public final class BrowserInspection {

  /// The project and publication that a report names.
  public record Input(
      Project project, Publications.@Nullable Snapshot snapshot, Map<String, String> paths) {
    /// The project whose classes this process loaded.
    public static Input project(Project project) {
      var classpath = System.getProperty("java.class.path", "").split(File.pathSeparator);
      return new Input(project, null, ProjectSources.capture(project.root(), List.of(classpath)));
    }
  }

  private record Viewport(
      int width, List<FocusStep> steps, @Nullable Object report, @Nullable StyleReport authored) {}

  private record Result(
      Publications.@Nullable Snapshot snapshot,
      String route,
      List<String> stylesheets,
      String engine,
      Inspection mode,
      String selector,
      String state,
      String ready,
      String from,
      List<Viewport> viewports) {}

  private final Measure request;
  private final URI route;
  private final List<String> stylesheets;
  private final StyleReport authored;
  private final Input input;
  private final List<Viewport> views = new ArrayList<>();
  private final StringBuilder output = new StringBuilder();
  // Text in the last measured element runs vertically, so its width is a block size.
  private boolean vertical;

  private BrowserInspection(Measure request, CompiledSite site, StyleReport authored, Input input) {
    this.request = request;
    this.route = PageAddress.of(request.route()).documentUri();
    this.stylesheets = site.page(request.route()).stylesheets();
    this.authored = authored;
    this.input = input;
  }

  /// Measures the route of `request`, which `site` must contain.
  public static Reply inspect(
      Measure request, CompiledSite site, StyleReport authored, Input input) {
    var inspection = new BrowserInspection(request, site, authored, input);
    try (var browser = LocalBrowser.open(request.engine(), site)) {
      return inspection.run(browser);
    } catch (Refusal refusal) {
      return refusal.reply();
    } catch (PlaywrightException failure) {
      return Reply.fail(4, "browser.failed", String.valueOf(failure.getMessage()), List.of());
    }
  }

  private Reply run(LocalBrowser browser) {
    var snapshot = input.snapshot();
    if (snapshot != null) {
      output.append(snapshot.describe()).append('\n');
    }
    for (var url : stylesheets) {
      output.append("stylesheet ").append(url).append('\n');
    }
    for (int width : request.widths()) {
      visit(browser, width);
    }
    var result =
        new Result(
            snapshot,
            route.toString(),
            stylesheets,
            request.engine(),
            request.mode(),
            request.selector(),
            request.state(),
            request.ready(),
            request.from(),
            views);
    var reply = Reply.ok(ProjectSources.describe(result, input.paths()), output.toString());
    for (var command : followUps()) {
      reply = reply.then(command);
    }
    return reply;
  }

  private void visit(LocalBrowser browser, int width) {
    var options =
        new Browser.NewPageOptions()
            .setViewportSize(width, 900)
            .setReducedMotion(ReducedMotion.REDUCE);
    try (var page = browser.browser().newPage(options)) {
      page.setDefaultTimeout(10000);
      var address = browser.siteUrl() + route.toASCIIString();
      var response = page.navigate(address);
      if (response == null || !response.ok()) {
        throw new Refusal(4, "browser.navigation", "Could not load " + route);
      }
      if (!request.ready().isBlank()) {
        try {
          page.locator("css=" + request.ready()).first().waitFor();
        } catch (TimeoutError missing) {
          throw new Refusal(
              3,
              "selector.ready",
              "Timed out waiting for " + request.ready() + " at " + width + "px.");
        }
      }
      var navigation = new Navigation(page, address);
      try {
        measure(page, width, navigation);
      } catch (PlaywrightException failure) {
        if (!navigation.changed()) {
          throw failure;
        }
      } catch (Refusal refusal) {
        if (!navigation.changed()) {
          throw refusal;
        }
      }
      if (navigation.changed()) {
        throw departure(browser, navigation.destination(), width);
      }
    }
  }

  private void measure(Page page, int width, Navigation navigation) {
    var steps = new ArrayList<FocusStep>();
    output.append(request.engine()).append(" ").append(width).append("px");
    if (!request.keys().isEmpty()) {
      output.append('\n');
      play(page, width, steps, navigation);
      if (navigation.changed()) {
        return;
      }
      for (var step : steps) {
        output.append(step.toText());
      }
    }
    if (request.mode() == Inspection.KEYBOARD) {
      views.add(new Viewport(width, steps, null, null));
      return;
    }

    boolean group = request.mode() == Inspection.LAYOUT && request.state().equals("rest");
    var target = find(page, request.selector(), request.state(), width, group);
    output.append(" ").append(request.state()).append(" ").append(request.selector()).append('\n');
    switch (request.mode()) {
      case KEYBOARD -> {}
      case ACCESSIBILITY -> {
        var report = AccessibilityReport.read(target, new Locator.AriaSnapshotJSONOptions());
        views.add(new Viewport(width, steps, report, null));
        output.append(report.toText());
      }
      case LAYOUT -> {
        var report = LayoutReport.measure(target);
        if (report.boxes().isEmpty()) {
          throw new Refusal(
              3,
              "selector.count",
              "No matches remaining for " + request.selector() + " at " + width + "px.");
        }
        views.add(new Viewport(width, steps, report, null));
        output.append(report.toText());
      }
      case PROPERTY -> {
        var report = styles(target);
        vertical =
            Boolean.TRUE.equals(
                target.evaluate(
                    "element => getComputedStyle(element).writingMode !== 'horizontal-tb'"));
        views.add(new Viewport(width, steps, report, report.related(authored)));
        output.append(report.toText(authored));
      }
    }
  }

  private BrowserStyleReport styles(Locator target) {
    try {
      return BrowserStyleReport.from(
          target.evaluate(BrowserStyleReport.script(), request.property()));
    } catch (PlaywrightException error) {
      if (String.valueOf(error.getMessage()).contains("Expected a CSS longhand")) {
        throw new Refusal(
            Reply.usage("Expected a CSS longhand or custom property: " + request.property()));
      }
      throw error;
    }
  }

  // Only one route has authored styles in this snapshot. Stop a new main-document request
  // before the browser can destroy its execution context, including a same-URL reload.
  // A fragment jump does not request a document and keeps the current source evidence.
  private static final class Navigation {
    private final Page page;
    private final String expected;
    private @Nullable String requested;

    Navigation(Page page, String expected) {
      this.page = page;
      this.expected = expected;
      page.route(
          "**/*",
          intercepted -> {
            var request = intercepted.request();
            if (request.isNavigationRequest() && request.frame().equals(page.mainFrame())) {
              if (requested == null) {
                requested = request.url();
              }
              intercepted.fulfill(new Route.FulfillOptions().setStatus(204));
            } else {
              intercepted.resume();
            }
          });
    }

    boolean changed() {
      var current = page.url();
      return requested != null || !(current.equals(expected) || current.startsWith(expected + "#"));
    }

    String destination() {
      return requested == null ? page.url() : requested;
    }
  }

  private Refusal departure(LocalBrowser browser, String url, int width) {
    var path = browser.path(url);
    var shown = path == null ? url : url.substring(browser.siteUrl().length());
    return new Refusal(
        Reply.fail(
            3,
            request.keys().isEmpty() ? "browser.navigation" : "keyboard.navigation",
            "Navigation to " + shown + " at " + width + "px requires a separate inspection.",
            path == null
                ? List.of()
                : List.of(
                    command(
                        LocalBrowser.decode(path),
                        List.of(width),
                        "--selector",
                        "body",
                        "--accessibility"))));
  }

  private List<List<String>> followUps() {
    var selector = request.selector();
    return switch (request.mode()) {
      case KEYBOARD -> {
        boolean focused = views.stream().allMatch(v -> v.steps().getLast().focus() != null);
        yield List.of(repeat(request.widths(), focused ? ":focus" : "body", "--accessibility"));
      }
      case ACCESSIBILITY -> List.of(repeat(request.widths(), selector, "--layout"));
      case LAYOUT -> sizes();
      case PROPERTY ->
          List.of(
              switch (request.property()) {
                case "width", "height" ->
                    repeat(
                        request.widths(),
                        selector,
                        "--property",
                        request.property().equals("width") == vertical
                            ? "block-size"
                            : "inline-size");
                default -> repeat(request.widths(), selector, "--layout");
              });
    };
  }

  // A positional path only identifies a box in the viewport where we observed it.
  private List<List<String>> sizes() {
    var commands = new ArrayList<List<String>>();
    var layouts = views.stream().map(Viewport::report).map(LayoutReport.class::cast).toList();
    for (int i = 0; i < views.size(); i++) {
      for (var box : layouts.get(i).boxes()) {
        var selector = box.selector();
        if (selector == null) {
          continue;
        }
        boolean shared =
            views.size() == 1
                || layouts.stream()
                    .allMatch(layout -> layout.boxes().stream().anyMatch(box::sameSubject));
        if (shared && i != 0) {
          continue;
        }
        var widths = shared ? request.widths() : List.of(views.get(i).width());
        commands.add(repeat(widths, selector, "--property", "inline-size"));
        if (box.origin().dimensions() != null) {
          commands.add(repeat(widths, selector, "--property", "block-size"));
        }
      }
    }
    return commands;
  }

  /// The same page in the same state with another measurement.
  private List<String> repeat(List<Integer> widths, String selector, String... measurement) {
    var options = new ArrayList<String>();
    if (!request.ready().isBlank()) {
      options.addAll(List.of("--ready", request.ready()));
    }
    if (!request.from().isBlank()) {
      options.addAll(List.of("--from", request.from()));
    }
    for (var key : request.keys()) {
      options.addAll(List.of("--press", key));
    }
    options.addAll(List.of("--state", request.state(), "--selector", selector));
    options.addAll(List.of(measurement));
    return command(request.route(), widths, options.toArray(String[]::new));
  }

  /// An inspection of `route` in the same engine and publication.
  private List<String> command(String route, List<Integer> widths, String... options) {
    var command = new ArrayList<>(List.of("inspect", route, "--engine", request.engine()));
    var snapshot = input.snapshot();
    if (snapshot != null) {
      command.addAll(List.of("--snapshot", snapshot.id()));
    } else if (input.project().reusable()) {
      command.add("--reuse");
    }
    for (int width : widths) {
      command.addAll(List.of("--width", Integer.toString(width)));
    }
    command.addAll(List.of(options));
    return input.project().command(command.toArray(String[]::new));
  }

  private void play(Page page, int width, List<FocusStep> steps, Navigation navigation) {
    if (!request.from().isBlank()) {
      find(page, request.from(), "focus", width, false);
    }
    steps.add(FocusStep.read(page, null));
    for (var key : request.keys()) {
      if (navigation.changed()) {
        return;
      }
      try {
        page.keyboard().press(key);
      } catch (PlaywrightException error) {
        if (String.valueOf(error.getMessage()).contains("Unknown key")) {
          throw new Refusal(
              Reply.usage("Unknown key " + key + ". Use one Playwright key per --press."));
        }
        throw error;
      }
      if (navigation.changed()) {
        return;
      }
      steps.add(FocusStep.read(page, key));
    }
  }

  /// Finds one element, or at least one for a `group`, and brings it into `state`.
  private static Locator find(Page page, String selector, String state, int width, boolean group) {
    var target = page.locator("css=" + selector);
    try {
      target
          .first()
          .waitFor(
              new Locator.WaitForOptions()
                  .setState(WaitForSelectorState.ATTACHED)
                  .setTimeout(3000));
    } catch (TimeoutError missing) {
      // A live view may publish the node after load. Report the final count below.
    }
    int count = target.count();
    if (count == 0 || (!group && count != 1)) {
      throw new Refusal(
          3,
          "selector.count",
          (group ? "Expected at least one match for " : "Expected one match for ")
              + selector
              + " at "
              + width
              + "px, found "
              + count);
    }
    page.evaluate("() => document.fonts.ready.then(() => true)");
    switch (state) {
      case "hover" -> target.hover();
      case "focus" -> target.focus();
      default -> {}
    }
    if (!state.equals("rest")
        && !Boolean.TRUE.equals(
            target.evaluate("(element, state) => element.matches(':' + state)", state))) {
      throw new Refusal(
          3, "selector.state", "Cannot " + state + " " + selector + " at " + width + "px.");
    }
    return target;
  }
}
