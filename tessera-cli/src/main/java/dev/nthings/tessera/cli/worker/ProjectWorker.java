package dev.nthings.tessera.cli.worker;

import dev.nthings.tessera.cli.browser.BrowserInspection;
import dev.nthings.tessera.cli.browser.BrowserProfile;
import dev.nthings.tessera.cli.browser.PreparedJourney;
import dev.nthings.tessera.cli.protocol.Exchange;
import dev.nthings.tessera.cli.protocol.Exchange.Question;
import dev.nthings.tessera.cli.protocol.Packaged;
import dev.nthings.tessera.cli.protocol.Project;
import dev.nthings.tessera.cli.protocol.Reply;
import dev.nthings.tessera.cli.protocol.Request;
import dev.nthings.tessera.cli.protocol.Request.Declarations;
import dev.nthings.tessera.cli.protocol.Request.Publish;
import dev.nthings.tessera.cli.protocol.Request.Tree;
import dev.nthings.tessera.cli.publication.Publications;
import dev.nthings.tessera.cli.publication.SiteArchive;
import dev.nthings.tessera.compiler.Inspector;
import dev.nthings.tessera.compiler.SiteProject;
import dev.nthings.tessera.diagnostic.StyleReport;
import dev.nthings.tessera.document.PageAddress;
import dev.nthings.tessera.inspect.SourceTracking;
import dev.nthings.tessera.page.CompilationException;
import dev.nthings.tessera.page.PageDocument;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;
import java.util.function.Function;
import java.util.stream.Collectors;

/// Launched on the project's runtime classpath. The request and result use plain data only.
public final class ProjectWorker {
  private ProjectWorker() {}

  public static void main(String... args) {
    int status = 1;
    try {
      var exchange = new Exchange(Path.of(args[0]));
      exchange.answer(run(exchange.question(), exchange));
      status = 0;
    } catch (Throwable failure) {
      failure.printStackTrace();
    }
    // A project may leave threads running, which would keep the JVM alive after the answer.
    System.exit(status);
  }

  private static Reply run(Question question, Exchange exchange) throws IOException {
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
      return Session.load(question, exchange);
    } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
      return Reply.fail(4, "site.load", question.site() + " " + failure, List.of());
    }
  }

  // The JVM resolves catch types when it verifies a class. Delay loading compiler types until
  // after the classpath and version checks, including when tessera-compiler is missing entirely.
  private static final class Session {
    private Session() {}

    static Reply load(Question question, Exchange exchange) throws ReflectiveOperationException {
      var project = question.project();
      try {
        return switch (question.request()) {
          case Request.Journey journey -> PreparedJourney.run(project, journey);
          case Request.Replay replay -> replay(project, replay);
          case Request.ReplayProfile replay ->
              replay(
                  project,
                  replay.id(),
                  replay.profile().route(),
                  content ->
                      BrowserProfile.run(replay.profile(), content.site(), content.snapshot()));
          case Request.Live live -> {
            var site =
                Class.forName(question.site())
                    .asSubclass(SiteProject.class)
                    .getConstructor()
                    .newInstance();
            boolean track = live.sources() || live instanceof Tree || live instanceof Declarations;
            yield SourceTracking.run(track, () -> inspect(project, site, live, exchange));
          }
        };
      } catch (MissingRoute missing) {
        return Reply.fail(
            3,
            "route.notFound",
            "No route " + missing.getMessage(),
            List.of(project.command("routes")));
      } catch (CompilationException failure) {
        // The message already lists the diagnostics.
        var message = String.valueOf(failure.getMessage());
        var rules =
            failure.diagnostics().stream()
                .map(d -> Reply.command("diagnose", d.rule()))
                .distinct()
                .toList();
        return new Reply(
            4,
            message,
            null,
            new Reply.Problem("site.invalid", message, rules),
            List.of(),
            failure.diagnostics(),
            List.of());
      }
    }

    private static Reply replay(Project project, Request.Replay replay) {
      var request = replay.measure();
      return replay(
          project,
          replay.id(),
          request.route(),
          content -> {
            var report = content.styles();
            return BrowserInspection.inspect(
                request,
                content.site(),
                report == null ? new StyleReport("", List.of(), List.of()) : report,
                new BrowserInspection.Input(project, content.snapshot(), content.paths()));
          });
    }

    private static Reply replay(
        Project project, String id, String route, Function<Publications.Publication, Reply> read) {
      var path = PageAddress.of(route).routePath();
      Publications.Publication publication;
      try {
        publication = Publications.load(project, id, path);
      } catch (IOException | RuntimeException unavailable) {
        return Publications.unavailable(project, id);
      }
      var site = publication.site();
      if (!site.pages().containsKey(path)) {
        return Reply.fail(
            3,
            "route.notFound",
            "No route "
                + path
                + " in snapshot "
                + id
                + ". Routes: "
                + String.join(", ", site.pages().keySet()),
            List.of());
      }
      return read.apply(publication)
          .withDiagnostics(site.warnings())
          .explainFailure(publication.snapshot().describe() + ". ");
    }

    private static final class MissingRoute extends RuntimeException {
      private static final long serialVersionUID = 1L;

      MissingRoute(String route) {
        super(route);
      }
    }

    private record Route(String path, String title) {}

    private static Reply inspect(
        Project project, SiteProject site, Request.Live request, Exchange exchange) {
      return switch (request) {
        case Request.ListRoutes _ -> routes(site);
        case Request.Preview preview -> {
          SiteArchive.write(
              Path.of(preview.destination()),
              site.compiler().withSources(true).compile(site.definition()));
          yield Reply.text("Compiled the preview");
        }
        case Publish publish -> Publications.publish(project, site, publish, exchange);
        case Tree tree -> {
          var result = Inspector.of(site.compiler()).tree(page(site, tree.route()));
          yield Reply.ok(result, result.toText()).withDiagnostics(result.warnings());
        }
        case Request.Profile profile -> {
          var compiled = site.compiler().compile(site.definition());
          var path = PageAddress.of(profile.route()).routePath();
          if (!compiled.pages().containsKey(path)) {
            throw new MissingRoute(path);
          }
          yield BrowserProfile.run(profile, compiled, null).withDiagnostics(compiled.warnings());
        }
        case Request.Measure measure -> {
          var snapshot =
              Inspector.of(site.compiler())
                  .route(site::definition, measure.route())
                  .orElseThrow(() -> new MissingRoute(measure.route()));
          yield BrowserInspection.inspect(
                  measure,
                  snapshot.site(),
                  snapshot.styles(),
                  BrowserInspection.Input.project(project))
              .withDiagnostics(snapshot.site().warnings());
        }
        case Declarations styles -> styles(site, styles);
      };
    }

    private static Reply routes(SiteProject site) {
      var routes =
          site.definition().routes().stream()
              .map(r -> new Route(r.path(), r.document().title()))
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
