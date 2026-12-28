package dev.nthings.tessera.showcase;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.css.Animation;
import dev.nthings.tessera.css.CssDuration;
import dev.nthings.tessera.css.Easing;
import dev.nthings.tessera.css.Keyframes;
import dev.nthings.tessera.css.ViewTransition;
import dev.nthings.tessera.inspect.PageTree;
import dev.nthings.tessera.inspect.SourceTracking;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.publish.SitePreviewServer;
import dev.nthings.tessera.publish.SiteWriter;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import java.net.URI;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/// Entry point; the list of pages drives routes, navigation, search and pagers.
public final class ShowcaseSite {

  private ShowcaseSite() {}

  /// Uses the same transition styles for the published site and browser tests.
  public static Compiler compiler() {
    var hero =
        ViewTransition.forKey(OverviewPage.DOCS_HERO)
            .timing(CssDuration.ms(420), Easing.easeInOut())
            .incoming(Animation.of(Keyframes.FADE_IN, CssDuration.ms(280), Easing.easeOut()));
    return Compiler.forSite().withDocumentStyles(hero);
  }

  /// Builds every page anew, so [SourceTracking] records the lines that built its elements.
  public static SiteDefinition createDefinition() {
    var pages =
        new ArrayList<>(
            List.of(
                LayoutPage.page(),
                NavigationPage.page(),
                OverlaysPage.page(),
                FormsPage.page(),
                DataPage.page(),
                DocsPage.page(),
                MotionPage.page()));
    pages.addFirst(OverviewPage.page(List.copyOf(pages)));
    var routes =
        pages.stream()
            .map(page ->
                SiteRoute.of(
                    page.path(),
                    PageDocument.of("Tessera — " + page.navLabel(), new Shell(pages, page))
                        .withDescription(page.summary())))
            .toList();
    return SiteDefinition.of(routes)
        .withBaseUrl(URI.create("http://localhost:8188"))
        .withAssets(Art.assets());
  }

  /// The element tree of one route, with the Java line that built each element.
  static String explain(SiteDefinition definition, String path) {
    var route =
        definition.route(path).orElseThrow(() -> new IllegalArgumentException("No route " + path));
    return SourceTracking.run(true, () -> PageTree.of(route.document())).toText();
  }

  /// Inspects one page without writing a site. Filters run after the single expansion.
  static String styles(String path, List<String> filters) {
    var report =
        compiler()
            .explainStyles(() ->
                createDefinition()
                    .route(path)
                    .orElseThrow(() -> new IllegalArgumentException("No route " + path))
                    .document());
    var args = filters.iterator();
    while (args.hasNext()) {
      var option = args.next();
      if (option.equals("--overrides")) {
        report = report.overrides();
      } else if (option.equals("--key")
          || option.equals("--property")
          || option.equals("--token")) {
        if (!args.hasNext()) {
          throw new IllegalArgumentException(option + " requires a value");
        }
        var value = args.next();
        report =
            switch (option) {
              case "--key" -> report.forKey(value);
              case "--token" -> report.forToken(value);
              default -> report.forProperty(value);
            };
      } else {
        throw new IllegalArgumentException("Unknown style filter " + option);
      }
    }
    return report.toText();
  }

  public static void main(String[] args) throws InterruptedException {
    if (args.length > 0 && args[0].equals("--styles")) {
      if (args.length < 2) {
        throw new IllegalArgumentException("--styles requires a route path");
      }
      System.out.print(styles(args[1], List.of(args).subList(2, args.length)));
      return;
    }
    var outputDir = Path.of("target/site");
    var serve = false;
    var port = 8080;
    var sources = false;
    String explain = null;

    for (var i = 0; i < args.length; i++) {
      switch (args[i]) {
        case "--output" -> {
          if (++i == args.length) {
            throw new IllegalArgumentException("--output requires a directory");
          }
          outputDir = Path.of(args[i]);
        }
        case "--serve" -> {
          serve = true;
          if (i + 1 < args.length && !args[i + 1].startsWith("--")) {
            port = Integer.parseInt(args[++i]);
          }
        }
        case "--sources" -> sources = true;
        case "--explain" -> {
          if (++i == args.length) {
            throw new IllegalArgumentException("--explain requires a route path");
          }
          explain = args[i];
        }
        default ->
            throw new IllegalArgumentException(
                "Unknown option "
                    + args[i]
                    + "; usage: [--output <dir>] [--serve [port]] [--sources] [--explain <route>]");
      }
    }

    var tracking = sources || explain != null;
    var definition = SourceTracking.run(tracking, ShowcaseSite::createDefinition);
    if (explain != null) {
      System.out.print(explain(definition, explain));
      return;
    }

    var compiled = SourceTracking.run(tracking, () -> compiler().compile(definition));
    SiteWriter.writeToDirectory(compiled, outputDir);
    System.out.println(
        "Compiled "
            + compiled.pages().size()
            + " routes and "
            + compiled.assets().size()
            + " files to "
            + outputDir.toAbsolutePath());

    if (serve) {
      try (var server = SitePreviewServer.start(compiled, port)) {
        System.out.println("Serving Tessera showcase at " + server.baseUrl() + " (Ctrl+C to stop)");
        Thread.currentThread().join();
      }
    }
  }
}
