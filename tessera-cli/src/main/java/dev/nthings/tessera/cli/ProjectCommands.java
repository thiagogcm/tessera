package dev.nthings.tessera.cli;

import java.nio.file.Path;
import org.aesh.command.CommandDefinition;
import org.aesh.command.invocation.CommandInvocation;
import org.aesh.command.option.Argument;
import org.aesh.command.option.Option;

abstract class ProjectCommands extends Action {
  @Option(
      name = "project",
      description =
          "Trusted Maven root containing tessera.properties, defaults to the current directory")
  private String project = ".";

  @Option(
      name = "resolve",
      hasValue = false,
      description = "Allow Maven to resolve missing dependencies")
  private boolean resolve;

  record Request(
      String operation,
      String route,
      String property,
      String key,
      String token,
      boolean overrides) {}

  abstract Request request();

  @Override
  final Reply run(CommandInvocation invocation) throws InterruptedException {
    var intent = request();
    if (!intent.token().isEmpty()
        && (!intent.token().startsWith("--") || intent.token().length() == 2)) {
      return Reply.usage("Expected a CSS custom property such as --control-font-size");
    }
    return ProjectRun.invoke(Path.of(project), resolve, intent);
  }

  @CommandDefinition(name = "routes", description = "List site routes from a trusted Maven project")
  public static final class Routes extends ProjectCommands {
    @Override
    Request request() {
      return new Request("routes", "", "", "", "", false);
    }
  }

  @CommandDefinition(
      name = "explain",
      description = "Show the expanded page tree and source lines in a trusted Maven project")
  public static final class Explain extends ProjectCommands {
    @Argument(required = true, description = "Site route")
    private String route = "";

    @Override
    Request request() {
      return new Request("explain", route, "", "", "", false);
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
    Request request() {
      return new Request("styles", route, property, key, token, overrides);
    }
  }
}
