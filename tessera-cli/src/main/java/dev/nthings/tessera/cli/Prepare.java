package dev.nthings.tessera.cli;

import dev.nthings.tessera.cli.reply.Reply;
import dev.nthings.tessera.cli.worker.Publications;
import dev.nthings.tessera.cli.worker.Request;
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
    var reply = site.invoke(new Request.Prepare(!release));
    if (reply.exit() == 0) {
      return reply;
    }
    return Publications.lastGood(site.root(), site.target(), !release)
        .map(id -> reply.explainFailure("Keeping snapshot " + id + ". "))
        .orElse(reply);
  }
}
