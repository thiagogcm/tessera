package dev.nthings.tessera.cli;

import com.microsoft.playwright.Browser;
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

/// Only the project worker for an explicit inspection has Playwright on its classpath.
final class BrowserInspection {
  private BrowserInspection() {}

  private sealed interface Viewport permits Styles, Layout, Accessibility {}

  private record Styles(int width, BrowserStyleReport report, StyleReport authored)
      implements Viewport {}

  private record Layout(int width, LayoutReport report) implements Viewport {}

  private record Accessibility(int width, AccessibilityReport report) implements Viewport {}

  private record Result(
      String route,
      String engine,
      String selector,
      String state,
      String ready,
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
        var target = page.locator("css=" + request.selector());
        try {
          target
              .first()
              .waitFor(
                  new com.microsoft.playwright.Locator.WaitForOptions()
                      .setState(com.microsoft.playwright.options.WaitForSelectorState.ATTACHED)
                      .setTimeout(3000));
        } catch (com.microsoft.playwright.TimeoutError missing) {
          // A live Java view may insert its target after the initial page load.
        }
        int count = target.count();
        boolean group = request.mode() == Inspection.LAYOUT && request.state().equals("rest");
        if (count == 0 || (!group && count != 1)) {
          return Reply.fail(
              3,
              "selector.count",
              (group ? "Expected at least one match for " : "Expected one match for ")
                  + request.selector()
                  + " at "
                  + width
                  + "px, found "
                  + count,
              List.of());
        }
        page.evaluate("() => document.fonts.ready.then(() => true)");
        switch (request.state()) {
          case "hover" -> target.hover();
          case "focus" -> target.focus();
          default -> {}
        }
        if (!request.state().equals("rest")
            && !Boolean.TRUE.equals(
                target.evaluate(
                    "(element, state) => element.matches(':' + state)", request.state()))) {
          return Reply.fail(
              3,
              "selector.state",
              "Cannot " + request.state() + " " + request.selector() + " at " + width + "px.",
              List.of());
        }
        output
            .append(request.engine())
            .append(" ")
            .append(width)
            .append("px ")
            .append(request.state())
            .append(" ")
            .append(request.selector())
            .append('\n');
        if (request.mode() == Inspection.ACCESSIBILITY) {
          var report = AccessibilityReport.read(target);
          views.add(new Accessibility(width, report));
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
          views.add(new Layout(width, report));
          output.append(report.toText());
        } else {
          var report =
              BrowserStyleReport.from(target.evaluate(BrowserStyles.script(), request.property()));
          views.add(new Styles(width, report, report.related(authored)));
          output.append(report.toText(authored));
        }
      }
    }
    return Reply.ok(
        new Result(
            route, request.engine(), request.selector(), request.state(), request.ready(), views),
        output.toString());
  }
}
