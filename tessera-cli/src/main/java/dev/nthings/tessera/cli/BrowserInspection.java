package dev.nthings.tessera.cli;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.options.ReducedMotion;
import dev.nthings.tessera.cli.ProjectCommands.Inspection;
import dev.nthings.tessera.cli.ProjectCommands.Measure;
import dev.nthings.tessera.diagnostic.StyleReport;
import dev.nthings.tessera.inspect.BrowserStyleReport;
import dev.nthings.tessera.inspect.BrowserStyles;
import dev.nthings.tessera.publish.SitePreviewServer;
import dev.nthings.tessera.site.CompiledSite;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/// Only the project worker for an explicit inspection has Playwright on its classpath.
final class BrowserInspection {
  private BrowserInspection() {}

  private record Viewport(
      int width, List<FocusStep> steps, @Nullable Object report, @Nullable StyleReport authored) {}

  private record Result(
      String route,
      String engine,
      Inspection mode,
      String selector,
      String state,
      String ready,
      String from,
      List<Viewport> viewports) {}

  static Reply inspect(Measure request, String route, CompiledSite site, StyleReport authored) {
    var options =
        new Playwright.CreateOptions().setEnv(Map.of("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1"));
    try (var playwright = Playwright.create(options);
        var browser =
            (request.engine().equals("chromium") ? playwright.chromium() : playwright.firefox())
                .launch();
        var server = SitePreviewServer.start(site, 0)) {
      return inspect(request, route, browser, server, authored);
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
      Browser browser,
      SitePreviewServer server,
      StyleReport authored) {
    var views = new ArrayList<Viewport>();
    var output = new StringBuilder();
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
        var steps = new ArrayList<FocusStep>();
        output.append(request.engine()).append(" ").append(width).append("px");
        if (!request.keys().isEmpty()) {
          output.append('\n');
          var problem = play(page, request, server.baseUrl(), width, steps);
          if (problem != null) {
            return problem;
          }
          for (var step : steps) {
            output.append(step.toText());
          }
        }
        if (request.mode() == Inspection.KEYBOARD) {
          views.add(new Viewport(width, steps, null, null));
          continue;
        }

        var target = page.locator("css=" + request.selector());
        boolean group = request.mode() == Inspection.LAYOUT && request.state().equals("rest");
        var failure = prepare(target, request.selector(), request.state(), width, group);
        if (failure != null) {
          return failure;
        }
        output
            .append(" ")
            .append(request.state())
            .append(" ")
            .append(request.selector())
            .append('\n');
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
      }
    }
    return Reply.ok(
        new Result(
            route,
            request.engine(),
            request.mode(),
            request.selector(),
            request.state(),
            request.ready(),
            request.from(),
            views),
        output.toString());
  }

  private static @Nullable Reply play(
      Page page, Measure request, String origin, int width, List<FocusStep> steps) {
    if (!request.from().isBlank()) {
      var start = page.locator("css=" + request.from());
      var failure = prepare(start, request.from(), "focus", width, false);
      if (failure != null) {
        return failure;
      }
    }
    steps.add(FocusStep.read(page, null));
    for (var key : request.keys()) {
      if (!page.url().startsWith(origin + "/")) {
        return Reply.fail(
            3, "keyboard.navigation", "Focus left the local site before " + key, List.of());
      }
      try {
        page.keyboard().press(key);
      } catch (PlaywrightException error) {
        if (String.valueOf(error.getMessage()).contains("Unknown key")) {
          return Reply.usage("Unknown key " + key + ". Use one Playwright key per --press.");
        }
        throw error;
      }
      if (!page.url().startsWith(origin + "/")) {
        return Reply.fail(3, "keyboard.navigation", "Left the local site on " + key, List.of());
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
