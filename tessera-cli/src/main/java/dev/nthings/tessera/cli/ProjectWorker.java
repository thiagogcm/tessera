package dev.nthings.tessera.cli;

import dev.nthings.tessera.cli.ProjectCommands.Declarations;
import dev.nthings.tessera.cli.ProjectCommands.Publish;
import dev.nthings.tessera.cli.ProjectCommands.Request;
import dev.nthings.tessera.cli.ProjectCommands.Tree;
import dev.nthings.tessera.inspect.PageTree;
import dev.nthings.tessera.inspect.SourceTracking;
import dev.nthings.tessera.page.CompilationException;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.publish.SiteWriter;
import dev.nthings.tessera.site.SiteProject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.stream.Collectors;

/// Launched on the project's runtime classpath. The request and result use plain data only.
public final class ProjectWorker {
  private ProjectWorker() {}

  public static void main(String... args) throws IOException {
    var type =
        Arrays.stream(Request.class.getPermittedSubclasses())
            .filter(t -> t.getSimpleName().equals(args[1]))
            .findFirst()
            .orElseThrow();
    var request = Catalog.JSON.fromJson(args[2], type.asSubclass(Request.class));
    var reply = run(args[0], request, args[4]);
    Files.writeString(Path.of(args[3]), Catalog.JSON.toJson(reply));
  }

  private static Reply run(String site, Request request, String target) throws IOException {
    var pom = new Properties();
    try (var input =
        ProjectWorker.class.getResourceAsStream(
            "/META-INF/maven/dev.nthings/tessera-compiler/pom.properties")) {
      if (input == null) {
        return Reply.fail(
            4,
            "project.classpath",
            "Add dev.nthings:tessera-compiler:"
                + Catalog.BUILD.version()
                + " to the site module's dependencies.",
            List.of(Reply.command("version")));
      }
      pom.load(input);
    }
    var version = pom.getProperty("version");
    if (!Catalog.BUILD.version().equals(version)) {
      return Reply.fail(
          4,
          "project.version",
          "Project uses tessera-compiler "
              + version
              + ". Install the matching CLI or update the project.",
          List.of(Reply.command("version")));
    }
    try {
      return Inspector.load(site, request, target);
    } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
      return Reply.fail(4, "site.load", site + " " + failure, List.of());
    }
  }

  // The JVM resolves catch types when it verifies a class. Delay loading compiler types until
  // after the classpath and version checks, including when tessera-compiler is missing entirely.
  private static final class Inspector {
    private Inspector() {}

    static Reply load(String site, Request request, String target)
        throws ReflectiveOperationException {
      try {
        var project =
            Class.forName(site).asSubclass(SiteProject.class).getConstructor().newInstance();
        var track = !(request instanceof Publish publish) || publish.sources();
        return SourceTracking.run(track, () -> inspect(project, request));
      } catch (MissingRoute missing) {
        return Reply.fail(
            3,
            "route.notFound",
            "No route " + missing.getMessage(),
            List.of(ProjectRun.routes(Path.of("").toAbsolutePath(), target)));
      } catch (CompilationException failure) {
        return Reply.fail(
            4,
            "site.invalid",
            failure.getMessage(),
            failure.diagnostics().stream()
                .map(d -> Reply.command("diagnose", d.rule()))
                .distinct()
                .toList());
      }
    }

    private static final class MissingRoute extends RuntimeException {
      private static final long serialVersionUID = 1L;

      MissingRoute(String route) {
        super(route);
      }
    }

    private record Route(String path, String title) {}

    private record Published(String output, int pages, int assets) {}

    private static Reply inspect(SiteProject site, Request request) {
      return switch (request) {
        case ProjectCommands.ListRoutes routes -> routes(site);
        case ProjectCommands.Snapshot snapshot ->
            PreviewSnapshot.write(
                Path.of(snapshot.destination()), site.compiler().compile(site.definition()));
        case Publish publish -> publish(site, publish);
        case Tree tree -> {
          var result = PageTree.of(page(site, tree.route()));
          yield Reply.ok(result, result.toText());
        }
        case ProjectCommands.Measure measure -> {
          var definition = site.definition();
          var route =
              definition
                  .route(measure.route())
                  .orElseThrow(() -> new MissingRoute(measure.route()));
          var compiler = site.compiler();
          yield BrowserInspection.inspect(
              measure,
              route.documentUri().toString(),
              compiler.compile(definition),
              compiler.explainStyles(() -> page(site, measure.route())));
        }
        case Declarations styles -> styles(site, styles);
      };
    }

    private static Reply publish(SiteProject site, Publish request) {
      var output = Path.of(request.output()).toAbsolutePath().normalize();
      var compiled = site.compiler().compile(site.definition());
      try {
        SiteWriter.writeToDirectory(compiled, output);
      } catch (IllegalArgumentException | java.io.UncheckedIOException failure) {
        return Reply.fail(4, "site.publish", failure.getMessage(), List.of());
      }
      var result =
          new Published(output.toString(), compiled.pages().size(), compiled.assets().size());
      return Reply.ok(
          result,
          "Published " + result.pages() + " pages and " + result.assets() + " assets to " + output);
    }

    private static Reply routes(SiteProject site) {
      var routes =
          site.definition().routes().stream()
              .map(r -> new Route(r.documentUri().toString(), r.document().title()))
              .toList();
      return Reply.ok(
          routes,
          routes.stream().map(r -> r.path() + "  " + r.title()).collect(Collectors.joining("\n")));
    }

    private static PageDocument page(SiteProject site, String route) {
      return site.definition().route(route).orElseThrow(() -> new MissingRoute(route)).document();
    }

    private static Reply styles(SiteProject site, Declarations request) {
      var styles = site.compiler().explainStyles(() -> page(site, request.route()));
      if (!request.token().isEmpty()) {
        styles = styles.forToken(request.token());
      }
      if (!request.property().isEmpty()) {
        styles = styles.forProperty(request.property());
      }
      if (!request.key().isEmpty()) {
        styles = styles.forKey(request.key());
      }
      if (request.overrides()) {
        styles = styles.overrides();
      }
      return Reply.ok(styles, styles.toText());
    }
  }
}
