package dev.nthings.tessera.cli;

import java.nio.file.Path;
import java.util.List;
import org.aesh.command.CommandDefinition;
import org.aesh.command.invocation.CommandInvocation;
import org.aesh.command.option.Argument;
import org.aesh.command.option.Option;

@Reference.Effects({
  "build-maven-project",
  "execute-project-code",
  "write-build-files",
  "resolve-with-flag"
})
abstract class ProjectCommands extends Action {
  @Option(
      name = "project",
      defaultValue = ".",
      description =
          "Trusted Maven root containing tessera.properties, defaults to the current directory")
  private String project = ".";

  @Option(
      name = "resolve",
      hasValue = false,
      description = "Allow Maven to resolve missing dependencies")
  private boolean resolve;

  @Option(name = "target", description = "Named site in tessera.properties, for example web")
  private String target = "";

  @Option(
      name = "reuse",
      hasValue = false,
      description = "Use existing classes and assets from an earlier build. Skips Maven.",
      exclusiveWith = "resolve")
  private boolean reuse;

  sealed interface Request {
    default boolean preview() {
      return this instanceof Snapshot
          || this instanceof Measure
          || this instanceof Publish publish && publish.sources();
    }
  }

  record ListRoutes() implements Request {}

  record Tree(String route) implements Request {}

  record Declarations(String route, String property, String key, String token, boolean overrides)
      implements Request {}

  enum Inspection {
    PROPERTY,
    LAYOUT,
    ACCESSIBILITY,
    KEYBOARD
  }

  record Measure(
      String route,
      String selector,
      Inspection mode,
      String property,
      List<Integer> widths,
      String engine,
      String state,
      String ready,
      String from,
      List<String> keys)
      implements Request {}

  record Publish(String output, boolean sources) implements Request {}

  record Snapshot(String destination) implements Request {}

  @Override
  final Reply run(CommandInvocation invocation) throws InterruptedException {
    return ProjectRun.open(Path.of(project), target, resolve, reuse, this);
  }

  abstract Reply execute(ProjectRun site) throws InterruptedException;

  @CommandDefinition(name = "build", description = "Publish a trusted Maven site to disk")
  @Reference.Effects({"publish-directory"})
  public static final class Build extends ProjectCommands {
    @Option(
        name = "output",
        description =
            "Site directory relative to the project, defaults to target/site or target/inspection/site with --sources")
    private String output = "";

    @Option(name = "sources", hasValue = false, description = "Include authoring locations in HTML")
    private boolean sources;

    @Override
    Reply execute(ProjectRun site) throws InterruptedException {
      if (output.isEmpty()) {
        output = sources ? "target/inspection/site" : "target/site";
      }
      if (output.isBlank()) {
        return Reply.usage("Choose a dedicated output directory.");
      }
      return site.invoke(new Publish(output, sources));
    }
  }

  @CommandDefinition(name = "routes", description = "List site routes from a trusted Maven project")
  public static final class Routes extends ProjectCommands {
    @Override
    Reply execute(ProjectRun site) throws InterruptedException {
      return site.invoke(new ListRoutes());
    }
  }

  @CommandDefinition(
      name = "explain",
      description = "Show the expanded page tree and source lines in a trusted Maven project")
  public static final class Explain extends ProjectCommands {
    @Argument(required = true, description = "Site route")
    private String route = "";

    @Override
    Reply execute(ProjectRun site) throws InterruptedException {
      return site.invoke(new Tree(route));
    }
  }

  @CommandDefinition(
      name = "styles",
      description = "Resolve authored styles and earlier declarations in a trusted Maven project")
  public static final class Styles extends ProjectCommands {
    @Argument(required = true, description = "Site route")
    private String route = "";

    @Option(name = "property", description = "CSS property")
    private String property = "";

    @Option(name = "key", description = "Utility class, component scope or document key")
    private String key = "";

    @Option(name = "token", description = "CSS custom property including the leading dashes")
    private String token = "";

    @Option(
        name = "overrides",
        hasValue = false,
        description = "Keep declarations that replaced earlier writes")
    private boolean overrides;

    @Override
    Reply execute(ProjectRun site) throws InterruptedException {
      if (!token.isEmpty() && (!token.startsWith("--") || token.length() == 2)) {
        return Reply.usage("Expected a CSS custom property such as --control-font-size");
      }
      return site.invoke(new Declarations(route, property, key, token, overrides));
    }
  }
}
