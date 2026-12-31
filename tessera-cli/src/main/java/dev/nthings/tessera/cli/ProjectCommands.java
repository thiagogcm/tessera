package dev.nthings.tessera.cli;

import dev.nthings.tessera.cli.process.ProjectRun;
import dev.nthings.tessera.cli.protocol.Project;
import dev.nthings.tessera.cli.protocol.Reply;
import dev.nthings.tessera.cli.protocol.Request.Declarations;
import dev.nthings.tessera.cli.protocol.Request.ListRoutes;
import dev.nthings.tessera.cli.protocol.Request.Publish;
import dev.nthings.tessera.cli.protocol.Request.Tree;
import java.nio.file.Path;
import org.aesh.command.CommandDefinition;
import org.aesh.command.invocation.CommandInvocation;
import org.aesh.command.option.Argument;
import org.aesh.command.option.Option;

@Reference.Effects({
  "build-maven-project",
  "compile-java-project",
  "execute-project-code",
  "write-build-files",
  "resolve-with-flag"
})
abstract class ProjectCommands extends Action {
  @Option(
      name = "project",
      defaultValue = ".",
      description =
          "Trusted project root containing tessera.properties, defaults to the current directory")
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

  @Override
  final Reply run(CommandInvocation invocation) throws InterruptedException {
    return ProjectRun.open(Path.of(project), target, resolve, reuse, this::execute);
  }

  abstract Reply execute(ProjectRun site) throws InterruptedException;

  @CommandDefinition(
      name = "build",
      description = "Publish a trusted site and save its replayable snapshot")
  @Reference.Effects({"publish-directory", "write-snapshot"})
  public static final class Build extends ProjectCommands {
    @Option(
        name = "output",
        description =
            "Site directory relative to the project, defaults to target/site or target/inspection/site with --sources")
    private String output = "";

    @Option(name = "sources", hasValue = false, description = "Include authoring locations in HTML")
    private boolean sources;

    @Option(
        name = "sizes",
        hasValue = false,
        description = "Report published bytes for HTML and external files, largest first")
    private boolean sizes;

    @Override
    Reply execute(ProjectRun site) throws InterruptedException {
      if (output.isEmpty()) {
        output = Project.outputs(sources) + "/site";
      }
      if (output.isBlank()) {
        return Reply.usage("Choose a dedicated output directory.");
      }
      return site.invoke(new Publish(output, sources, sizes));
    }
  }

  @CommandDefinition(name = "routes", description = "List site routes from a trusted project")
  public static final class Routes extends ProjectCommands {
    @Override
    Reply execute(ProjectRun site) throws InterruptedException {
      return site.invoke(new ListRoutes());
    }
  }

  @CommandDefinition(
      name = "explain",
      description = "Show the expanded page tree and source lines in a trusted project")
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
      description = "Resolve authored styles and earlier declarations in a trusted project")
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
