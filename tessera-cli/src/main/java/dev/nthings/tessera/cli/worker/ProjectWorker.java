package dev.nthings.tessera.cli.worker;

import dev.nthings.tessera.cli.browser.BrowserInspection;
import dev.nthings.tessera.cli.browser.BrowserJourney;
import dev.nthings.tessera.cli.protocol.Packaged;
import dev.nthings.tessera.cli.protocol.Reply;
import dev.nthings.tessera.cli.protocol.Request;
import dev.nthings.tessera.cli.protocol.Request.Declarations;
import dev.nthings.tessera.cli.protocol.Request.Publish;
import dev.nthings.tessera.cli.protocol.Request.Tree;
import dev.nthings.tessera.cli.publication.PreviewSnapshot;
import dev.nthings.tessera.cli.publication.Publications;
import dev.nthings.tessera.compiler.Inspector;
import dev.nthings.tessera.compiler.SiteProject;
import dev.nthings.tessera.diagnostic.StyleReport;
import dev.nthings.tessera.document.PageAddress;
import dev.nthings.tessera.inspect.SourceTracking;
import dev.nthings.tessera.page.CompilationException;
import dev.nthings.tessera.page.PageDocument;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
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
    var request = Packaged.JSON.fromJson(args[2], type.asSubclass(Request.class));
    var reply = run(args[0], request, args[4], Path.of(args[3]).getParent());
    Files.writeString(Path.of(args[3]), Packaged.JSON.toJson(reply));
  }

  private static Reply run(String site, Request request, String target, Path work)
      throws IOException {
    var pom = new Properties();
    try (var input =
        ProjectWorker.class.getResourceAsStream(
            "/META-INF/maven/dev.nthings/tessera-compiler/pom.properties")) {
      if (input == null) {
        return Reply.fail(
            4,
            "project.classpath",
            "Add dev.nthings:tessera-compiler:"
                + Packaged.BUILD.version()
                + " to the site module's dependencies.",
            List.of(Reply.command("version")));
      }
      pom.load(input);
    }
    var version = pom.getProperty("version");
    if (!Packaged.BUILD.version().equals(version)) {
      return Reply.fail(
          4,
          "project.version",
          "Project uses tessera-compiler "
              + version
              + ". Install the matching CLI or update the project.",
          List.of(Reply.command("version")));
    }
    try {
      return Session.load(site, request, target, work);
    } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
      return Reply.fail(4, "site.load", site + " " + failure, List.of());
    }
  }

  // The JVM resolves catch types when it verifies a class. Delay loading compiler types until
  // after the classpath and version checks, including when tessera-compiler is missing entirely.
  private static final class Session {
    private Session() {}

    static Reply load(String site, Request request, String target, Path work)
        throws ReflectiveOperationException {
      try {
        if (request instanceof Request.Journey journey) {
          return BrowserJourney.run(target, journey);
        }
        if (request instanceof Request.Replay replay) {
          return replay(target, replay);
        }
        var project =
            Class.forName(site).asSubclass(SiteProject.class).getConstructor().newInstance();
        boolean track =
            request.preview() || request instanceof Tree || request instanceof Declarations;
        return SourceTracking.run(track, () -> inspect(project, request, target, work));
      } catch (MissingRoute missing) {
        return Reply.fail(
            3,
            "route.notFound",
            "No route " + missing.getMessage(),
            List.of(Reply.routes(Path.of("").toAbsolutePath(), target)));
      } catch (CompilationException failure) {
        return Reply.fail(
                4,
                "site.invalid",
                failure.getMessage(),
                failure.diagnostics().stream()
                    .map(d -> Reply.command("diagnose", d.rule()))
                    .distinct()
                    .toList())
            .withDiagnostics(failure.diagnostics());
      }
    }

    private static Reply replay(String target, Request.Replay replay) {
      var root = Path.of("").toAbsolutePath();
      var request = replay.measure();
      var address = PageAddress.of(request.route());
      var path = address.routePath();
      PreviewSnapshot.Contents content;
      try {
        content = Publications.load(root, target, replay.id(), path);
      } catch (IOException | RuntimeException unavailable) {
        return Publications.unavailable(root, target, replay.id());
      }
      if (!content.site().pages().containsKey(path)) {
        return Reply.fail(
            3,
            "route.notFound",
            "No route "
                + path
                + " in snapshot "
                + replay.id()
                + ". Routes: "
                + String.join(", ", content.site().pages().keySet()),
            List.of());
      }
      var snapshot =
          new Publications.Snapshot(replay.id(), Objects.requireNonNull(content.publication()));
      var input = new BrowserInspection.Input(target, snapshot, content.paths());
      var report = content.styles();
      if (report == null) {
        report = new StyleReport("", List.of(), List.of());
      }
      return BrowserInspection.inspect(
              request, address.documentUri().toString(), content.site(), report, input)
          .withDiagnostics(content.site().warnings())
          .explainFailure(snapshot.describe() + ". ");
    }

    private static final class MissingRoute extends RuntimeException {
      private static final long serialVersionUID = 1L;

      MissingRoute(String route) {
        super(route);
      }
    }

    private record Route(String path, String title) {}

    private static Reply inspect(SiteProject site, Request request, String target, Path work) {
      return switch (request) {
        case Request.Replay _, Request.Journey _ ->
            throw new IllegalStateException("Replay has no project");
        case Request.ListRoutes routes -> routes(site);
        case Request.Snapshot snapshot ->
            PreviewSnapshot.write(
                Path.of(snapshot.destination()),
                site.compiler().withSources(snapshot.preview()).compile(site.definition()));
        case Publish publish -> Publications.publish(target, site, publish, work);
        case Tree tree -> {
          var result = Inspector.of(site.compiler()).tree(page(site, tree.route()));
          yield Reply.ok(result, result.toText()).withDiagnostics(result.warnings());
        }
        case Request.Measure measure -> {
          var snapshot =
              Inspector.of(site.compiler())
                  .site(site::definition, measure.route())
                  .orElseThrow(() -> new MissingRoute(measure.route()));
          yield BrowserInspection.inspect(
                  measure,
                  snapshot.documentUri(),
                  snapshot.site(),
                  snapshot.styles(),
                  BrowserInspection.Input.project(target))
              .withDiagnostics(snapshot.site().warnings());
        }
        case Declarations styles -> styles(site, styles);
      };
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
      var styles = Inspector.of(site.compiler()).styles(() -> page(site, request.route()));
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
      return Reply.ok(styles, styles.toText()).withDiagnostics(styles.warnings());
    }
  }
}
