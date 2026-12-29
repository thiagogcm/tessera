package dev.nthings.tessera.cli;

import dev.nthings.tessera.inspect.PageTree;
import dev.nthings.tessera.inspect.SourceTracking;
import dev.nthings.tessera.page.CompilationException;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.SiteProject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/// Launched on the project's runtime classpath. The request and result use plain data only.
public final class ProjectWorker {
  private ProjectWorker() {}

  public static void main(String... args) throws IOException {
    var request = Catalog.JSON.fromJson(args[1], ProjectCommands.Request.class);
    var reply = run(args[0], request);
    Files.writeString(Path.of(args[2]), Catalog.JSON.toJson(reply));
  }

  private static Reply run(String site, ProjectCommands.Request request) throws IOException {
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
      return Inspector.load(site, request);
    } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
      return Reply.fail(4, "site.load", site + " " + failure, List.of());
    }
  }

  // The JVM resolves catch types when it verifies a class. Delay loading compiler types until
  // after the classpath and version checks, including when tessera-compiler is missing entirely.
  private static final class Inspector {
    private Inspector() {}

    static Reply load(String site, ProjectCommands.Request request)
        throws ReflectiveOperationException {
      try {
        var project =
            Class.forName(site).asSubclass(SiteProject.class).getConstructor().newInstance();
        return SourceTracking.run(true, () -> inspect(project, request));
      } catch (MissingRoute missing) {
        return Reply.fail(
            3,
            "route.notFound",
            "No route " + request.route(),
            List.of(Reply.command("routes", "--project", Path.of("").toAbsolutePath().toString())));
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
    }

    private record Route(String path, String title) {}

    private static Reply inspect(SiteProject site, ProjectCommands.Request request) {
      if (request.operation().equals("routes")) {
        var routes =
            site.definition().routes().stream()
                .map(r -> new Route(r.documentUri().toString(), r.document().title()))
                .toList();
        return Reply.ok(
            routes,
            routes.stream()
                .map(r -> r.path() + "  " + r.title())
                .collect(Collectors.joining("\n")));
      }
      // Build the site once, inside the compiler's declaration-history scope for style queries.
      Supplier<PageDocument> page =
          () -> site.definition().route(request.route()).orElseThrow(MissingRoute::new).document();
      if (request.operation().equals("explain")) {
        var tree = PageTree.of(page.get());
        return Reply.ok(tree, tree.toText());
      }
      var styles = site.compiler().explainStyles(page);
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
