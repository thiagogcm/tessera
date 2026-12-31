package dev.nthings.tessera.cli;

import dev.nthings.tessera.cli.process.ProjectRun;
import dev.nthings.tessera.cli.protocol.Reply;
import dev.nthings.tessera.cli.protocol.Request;
import org.aesh.command.CommandDefinition;
import org.aesh.command.option.Option;

@CommandDefinition(
    name = "prepare",
    description = "Freeze a trusted site for repeatable inspection and preview")
@Reference.Effects({"write-snapshot"})
public final class Prepare extends ProjectCommands {
  @Option(
      name = "release",
      hasValue = false,
      description = "Prepare release output without authoring information")
  private boolean release;

  @Override
  Reply execute(ProjectRun site) throws InterruptedException {
    return site.invoke(new Request.Publish("", !release, false));
  }
}
