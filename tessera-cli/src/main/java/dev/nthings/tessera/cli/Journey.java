package dev.nthings.tessera.cli;

import dev.nthings.tessera.cli.Browsers.Engine;
import dev.nthings.tessera.cli.process.ProjectRun;
import dev.nthings.tessera.cli.protocol.Reply;
import dev.nthings.tessera.cli.protocol.Request;
import java.nio.file.Path;
import org.aesh.command.CommandDefinition;
import org.aesh.command.invocation.CommandInvocation;
import org.aesh.command.option.Argument;
import org.aesh.command.option.Option;

@CommandDefinition(
    name = "journey",
    description = "Validate an ordered browser plan or run it against one prepared publication")
@Reference.Effects({
  "read-plan",
  "listen-loopback-with-run",
  "launch-browser-with-run",
  "execute-page-scripts-with-run",
  "perform-actions-with-run",
  "write-screenshots-with-flag"
})
public final class Journey extends Action {
  @Argument(required = true, description = "Starting site route")
  private String route = "";

  @Option(
      name = "project",
      defaultValue = ".",
      description = "Trusted project containing the prepared snapshot")
  private String project = ".";

  @Option(name = "target", description = "Site target used for preparation")
  private String target = "";

  @Option(name = "snapshot", required = true, description = "Publication ID returned by prepare")
  private String snapshot = "";

  @Option(
      name = "engine",
      defaultValue = "chromium",
      description = "Browser to use, defaults to chromium")
  private Engine engine = Engine.CHROMIUM;

  @Option(
      name = "plan",
      required = true,
      description = "Path to a UTF-8 JSON plan. See tessera api journey.")
  private String plan = "";

  @Option(
      name = "run",
      hasValue = false,
      description = "Execute the reviewed actions in a fresh browser context")
  private boolean run;

  @Option(
      name = "screenshots",
      description = "Create a new directory for unredacted PNGs at measure steps")
  private String screenshots = "";

  @Override
  Reply run(CommandInvocation invocation) throws InterruptedException {
    if (!run && !screenshots.isEmpty()) {
      return Reply.usage("Screenshots require --run.");
    }
    var request =
        new Request.Journey(
            route,
            snapshot,
            engine.id(),
            Path.of(plan).toAbsolutePath().normalize().toString(),
            run,
            screenshots.isEmpty()
                ? ""
                : Path.of(screenshots).toAbsolutePath().normalize().toString());
    return ProjectRun.open(Path.of(project), target, false, false, site -> site.invoke(request));
  }
}
