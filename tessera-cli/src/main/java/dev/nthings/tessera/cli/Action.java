package dev.nthings.tessera.cli;

import dev.nthings.tessera.cli.protocol.Reply;
import org.aesh.command.Command;
import org.aesh.command.CommandResult;
import org.aesh.command.invocation.CommandInvocation;
import org.aesh.command.option.Option;

abstract class Action implements Command<CommandInvocation> {
  @Option(
      name = "help",
      shortName = 'h',
      hasValue = false,
      overrideRequired = true,
      description = "Show command help")
  private boolean help;

  private Reply reply = Reply.usage("Missing command");

  @Override
  public final CommandResult execute(CommandInvocation invocation) throws InterruptedException {
    reply = help ? Reply.text(invocation.getHelpInfo()) : run(invocation);
    return CommandResult.valueOf(reply.exit());
  }

  final Reply reply() {
    return reply;
  }

  Reply run(CommandInvocation invocation) throws InterruptedException {
    return Reply.text(invocation.getHelpInfo());
  }
}
