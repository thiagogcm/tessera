package dev.nthings.tessera.showcase.e2e;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.options.ReducedMotion;
import dev.nthings.tessera.compiler.BrowserStyleReport;
import dev.nthings.tessera.compiler.BrowserStyles;
import dev.nthings.tessera.compiler.SitePreviewServer;
import dev.nthings.tessera.compiler.SourceTracking;
import dev.nthings.tessera.showcase.ShowcaseSite;
import java.util.Locale;

/// Runs only on the test classpath, against a freshly compiled showcase.
public final class InspectStyles {
  private InspectStyles() {}

  public static void main(String[] args) {
    var path = System.getenv("route");
    var selector = System.getenv("selector");
    var property = System.getenv("property");
    var state = System.getenv("state");
    var engine = Engine.valueOf(System.getenv("engine").toUpperCase(Locale.ROOT));
    var compiler = ShowcaseSite.compiler();
    var definition = SourceTracking.run(true, ShowcaseSite::createDefinition);
    var route =
        definition.route(path).orElseThrow(() -> new IllegalArgumentException("No route " + path));
    var site = SourceTracking.run(true, () -> compiler.compile(definition));
    var authored =
        compiler.explainStyles(
            () -> ShowcaseSite.createDefinition().route(path).orElseThrow().document());
    try (var server = SitePreviewServer.start(site, 0);
        var playwright = Playwright.create();
        var browser = engine.type(playwright).launch()) {
      for (var width : System.getenv("widths").split(",", -1)) {
        var page = browser.newPage();
        page.setViewportSize(Integer.parseInt(width), Session.HEIGHT);
        page.emulateMedia(new Page.EmulateMediaOptions().setReducedMotion(ReducedMotion.REDUCE));
        page.navigate(server.baseUrl() + route.documentUri());
        System.out.println(engine + " " + width + "px " + state + " " + selector);
        System.out.print(inspect(page, selector, property, state).toText(authored));
        page.close();
      }
    }
  }

  static BrowserStyleReport inspect(Page page, String selector, String property, String state) {
    var target = page.locator(selector);
    var count = target.count();
    if (count != 1) {
      throw new IllegalArgumentException(
          "Expected one element for " + selector + ", found " + count);
    }
    switch (state) {
      case "rest" -> {}
      case "hover" -> target.hover();
      case "focus" -> target.focus();
      default -> throw new IllegalArgumentException("Expected rest, hover or focus");
    }
    return BrowserStyleReport.from(target.evaluate(BrowserStyles.script(), property));
  }
}
