package dev.nthings.tessera.cli.browser;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.options.ReducedMotion;
import dev.nthings.tessera.cli.protocol.Project;
import dev.nthings.tessera.cli.protocol.Reply;
import dev.nthings.tessera.cli.protocol.Request.Inspection;
import dev.nthings.tessera.cli.protocol.Request.Measure;
import dev.nthings.tessera.cli.publication.ProjectSources;
import dev.nthings.tessera.cli.publication.Publications;
import dev.nthings.tessera.diagnostic.StyleReport;
import dev.nthings.tessera.inspect.BrowserStyleReport;
import dev.nthings.tessera.inspect.BrowserStyles;
import dev.nthings.tessera.publish.SitePreviewServer;
import dev.nthings.tessera.site.CompiledSite;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/// Only the project worker for an explicit inspection has Playwright on its classpath.
public final class BrowserInspection {
  private BrowserInspection() {}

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

  public static Reply inspect(
      Measure request, String route, CompiledSite site, StyleReport authored, Input projectTarget) {
    var options =
        new Playwright.CreateOptions().setEnv(Map.of("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1"));
    try (var playwright = Playwright.create(options);
        var browser =
            (request.engine().equals("chromium") ? playwright.chromium() : playwright.firefox())
                .launch();
        var server = SitePreviewServer.start(site, 0)) {
      return inspect(
          request,
          route,
          site.stylesheets(request.route()),
          browser,
          server,
          authored,
          projectTarget);
    } catch (PlaywrightException failure) {
      var detail = String.valueOf(failure.getMessage());
      if (detail.contains("Executable doesn't exist")
          || detail.contains("executable doesn't exist")) {
        return Reply.fail(
            4,
            "browser.missing",
            "Install " + request.engine() + " for this Tessera release.",
            List.of(Reply.command("browsers", "install", request.engine())));
      }
      return Reply.fail(4, "browser.failed", detail, List.of());
    }
  }

  private static Reply inspect(
      Measure request,
      String route,
      List<String> stylesheets,
      Browser browser,
      SitePreviewServer server,
      StyleReport authored,
      Input projectTarget) {
    var views = new ArrayList<Viewport>();
    var output = new StringBuilder();
    var snapshot = projectTarget.snapshot();
    if (snapshot != null) {
      output.append(snapshot.describe()).append('\n');
    }
    for (var url : stylesheets) {
      output.append("stylesheet ").append(url).append('\n');
    }
    for (int width : request.widths()) {
      var options =
          new Browser.NewPageOptions()
              .setViewportSize(width, 900)
              .setReducedMotion(ReducedMotion.REDUCE);
      try (Page page = browser.newPage(options)) {
        page.setDefaultTimeout(10000);
        var response = page.navigate(server.baseUrl() + route);
        if (response == null || !response.ok()) {
          return Reply.fail(4, "browser.navigation", "Could not load " + route, List.of());
        }
        if (!request.ready().isBlank()) {
          try {
            page.locator("css=" + request.ready()).first().waitFor();
          } catch (com.microsoft.playwright.TimeoutError missing) {
            return Reply.fail(
                3,
                "selector.ready",
                "Timed out waiting for " + request.ready() + " at " + width + "px.",
                List.of());
          }
        }
        var navigation = new Navigation(page, server.baseUrl(), route);
        Reply failure;
        try {
          failure = measure(page, request, width, views, output, authored, navigation);
        } catch (PlaywrightException error) {
          if (!navigation.changed()) {
            throw error;
          }
          return navigation.problem(request, projectTarget, width);
        }
        if (navigation.changed()) {
          return navigation.problem(request, projectTarget, width);
        }
        if (failure != null) {
          return failure;
        }
      }
    }
    var result =
        new Result(
            snapshot,
            route,
            stylesheets,
            request.engine(),
            request.mode(),
            request.selector(),
            request.state(),
            request.ready(),
            request.from(),
            views);
    var reply = Reply.ok(ProjectSources.describe(result, projectTarget.paths()), output.toString());
    return followUp(reply, request, projectTarget, views);
  }

  private static @Nullable Reply measure(
      Page page,
      Measure request,
      int width,
      List<Viewport> views,
      StringBuilder output,
      StyleReport authored,
      Navigation navigation) {
    var steps = new ArrayList<FocusStep>();
    output.append(request.engine()).append(" ").append(width).append("px");
    if (!request.keys().isEmpty()) {
      output.append('\n');
      var problem = play(page, request, width, steps, navigation);
      if (problem != null || navigation.changed()) {
        return problem;
      }
      for (var step : steps) {
        output.append(step.toText());
      }
    }
    if (request.mode() == Inspection.KEYBOARD) {
      views.add(new Viewport(width, steps, null, null));
      return null;
    }

    var target = page.locator("css=" + request.selector());
    boolean group = request.mode() == Inspection.LAYOUT && request.state().equals("rest");
    var failure = prepare(target, request.selector(), request.state(), width, group);
    if (failure != null) {
      return failure;
    }
    output.append(" ").append(request.state()).append(" ").append(request.selector()).append('\n');
    if (request.mode() == Inspection.ACCESSIBILITY) {
      var report = AccessibilityReport.read(target, new Locator.AriaSnapshotJSONOptions());
      views.add(new Viewport(width, steps, report, null));
      output.append(report.toText());
    } else if (request.mode() == Inspection.LAYOUT) {
      var report = LayoutReport.measure(target);
      if (report.boxes().isEmpty()) {
        return Reply.fail(
            3,
            "selector.count",
            "No matches remaining for " + request.selector() + " at " + width + "px.",
            List.of());
      }
      views.add(new Viewport(width, steps, report, null));
      output.append(report.toText());
    } else {
      var report =
          BrowserStyleReport.from(target.evaluate(BrowserStyles.script(), request.property()));
      views.add(new Viewport(width, steps, report, report.related(authored)));
      output.append(report.toText(authored));
    }
    return null;
  }

  // Only one route has authored styles in this snapshot. Stop a new main-document request
  // before the browser can destroy its execution context, including a same-URL reload.
  // A fragment jump does not request a document and keeps the current source evidence.
  private static final class Navigation {
    private final Page page;
    private final String origin;
    private final String expected;
    private @Nullable String destination;

    Navigation(Page page, String origin, String route) {
      this.page = page;
      this.origin = origin;
      expected = origin + route;
      page.route(
          "**/*",
          intercepted -> {
            var request = intercepted.request();
            if (request.isNavigationRequest() && request.frame().equals(page.mainFrame())) {
              if (destination == null) {
                destination = request.url();
              }
              intercepted.fulfill(
                  new com.microsoft.playwright.Route.FulfillOptions().setStatus(204));
            } else {
              intercepted.resume();
            }
          });
    }

    boolean changed() {
      var current = page.url();
      return destination != null
          || !(current.equals(expected) || current.startsWith(expected + "#"));
    }

    Reply problem(Measure request, Input target, int width) {
      var url = destination == null ? page.url() : destination;
      boolean local = url.startsWith(origin + "/");
      var path = local ? url.substring(origin.length()) : url;
      var commands = new ArrayList<List<String>>();
      if (local) {
        var probe =
            new Measure(
                java.net.URI.create(url).getRawPath(),
                "body",
                Inspection.ACCESSIBILITY,
                "",
                List.of(width),
                request.engine(),
                "rest",
                "",
                "",
                List.of());
        commands.add(next(probe, target, "body", "--accessibility"));
      }
      return Reply.fail(
          3,
          request.keys().isEmpty() ? "browser.navigation" : "keyboard.navigation",
          "Navigation to " + path + " at " + width + "px requires a separate inspection.",
          commands);
    }
  }

  private static Reply followUp(
      Reply reply, Measure request, Input projectTarget, List<Viewport> views) {
    var selector = request.selector();
    return switch (request.mode()) {
      case KEYBOARD ->
          reply.then(
              next(
                  request,
                  projectTarget,
                  views.stream().allMatch(v -> v.steps().getLast().focus() != null)
                      ? ":focus"
                      : "body",
                  "--accessibility"));
      case ACCESSIBILITY -> reply.then(next(request, projectTarget, selector, "--layout"));
      case LAYOUT -> sizes(reply, request, projectTarget, views);
      case PROPERTY ->
          reply.then(
              switch (request.property()) {
                case "width" -> next(request, projectTarget, selector, "--property", "inline-size");
                case "height" -> next(request, projectTarget, selector, "--property", "block-size");
                default -> next(request, projectTarget, selector, "--layout");
              });
    };
  }

  // A positional path only identifies a box in the viewport where we observed it.
  private static Reply sizes(Reply reply, Measure request, Input target, List<Viewport> views) {
    var layouts =
        views.stream()
            .map(v -> (LayoutReport) java.util.Objects.requireNonNull(v.report()))
            .toList();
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
        reply = reply.then(next(request, target, widths, selector, "--property", "inline-size"));
        if (box.origin().dimensions() != null) {
          reply = reply.then(next(request, target, widths, selector, "--property", "block-size"));
        }
      }
    }
    return reply;
  }

  private static List<String> next(Measure request, Input target, String selector, String... mode) {
    return next(request, target, request.widths(), selector, mode);
  }

  private static List<String> next(
      Measure request, Input target, List<Integer> widths, String selector, String... mode) {
    var command =
        new ArrayList<>(List.of("inspect", request.route(), "--engine", request.engine()));
    var snapshot = target.snapshot();
    if (snapshot != null) {
      command.addAll(List.of("--snapshot", snapshot.id()));
    } else if (target.project().reusable()) {
      command.add("--reuse");
    }
    for (int width : widths) {
      command.addAll(List.of("--width", Integer.toString(width)));
    }
    if (!request.ready().isBlank()) {
      command.addAll(List.of("--ready", request.ready()));
    }
    if (!request.from().isBlank()) {
      command.addAll(List.of("--from", request.from()));
    }
    for (var key : request.keys()) {
      command.addAll(List.of("--press", key));
    }
    command.addAll(List.of("--state", request.state(), "--selector", selector));
    command.addAll(List.of(mode));
    return target.project().command(command.toArray(String[]::new));
  }

  private static @Nullable Reply play(
      Page page, Measure request, int width, List<FocusStep> steps, Navigation navigation) {
    if (!request.from().isBlank()) {
      var start = page.locator("css=" + request.from());
      var failure = prepare(start, request.from(), "focus", width, false);
      if (failure != null) {
        return failure;
      }
    }
    steps.add(FocusStep.read(page, null));
    for (var key : request.keys()) {
      if (navigation.changed()) {
        break;
      }
      try {
        page.keyboard().press(key);
      } catch (PlaywrightException error) {
        if (String.valueOf(error.getMessage()).contains("Unknown key")) {
          return Reply.usage("Unknown key " + key + ". Use one Playwright key per --press.");
        }
        throw error;
      }
      if (navigation.changed()) {
        break;
      }
      steps.add(FocusStep.read(page, key));
    }
    return null;
  }

  private static @Nullable Reply prepare(
      Locator target, String selector, String state, int width, boolean group) {
    try {
      target
          .first()
          .waitFor(
              new Locator.WaitForOptions()
                  .setState(com.microsoft.playwright.options.WaitForSelectorState.ATTACHED)
                  .setTimeout(3000));
    } catch (com.microsoft.playwright.TimeoutError missing) {
      // A live view may publish the node after load. Report the final count below.
    }
    int count = target.count();
    if (count == 0 || (!group && count != 1)) {
      return Reply.fail(
          3,
          "selector.count",
          (group ? "Expected at least one match for " : "Expected one match for ")
              + selector
              + " at "
              + width
              + "px, found "
              + count,
          List.of());
    }
    target.page().evaluate("() => document.fonts.ready.then(() => true)");
    switch (state) {
      case "hover" -> target.hover();
      case "focus" -> target.focus();
      default -> {}
    }
    if (!state.equals("rest")
        && !Boolean.TRUE.equals(
            target.evaluate("(element, state) => element.matches(':' + state)", state))) {
      return Reply.fail(
          3,
          "selector.state",
          "Cannot " + state + " " + selector + " at " + width + "px.",
          List.of());
    }
    return null;
  }
}
