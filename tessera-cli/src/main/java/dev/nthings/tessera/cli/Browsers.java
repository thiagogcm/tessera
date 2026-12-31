package dev.nthings.tessera.cli;

import com.google.gson.Gson;
import dev.nthings.tessera.cli.protocol.Reply;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.aesh.command.CommandDefinition;
import org.aesh.command.invocation.CommandInvocation;
import org.aesh.command.option.Argument;
import org.aesh.command.option.Option;
import org.jspecify.annotations.Nullable;

@CommandDefinition(
    name = "browsers",
    description = "Manage the optional Playwright browsers",
    groupCommands = Browsers.Install.class)
public final class Browsers extends Action {
  enum Engine {
    CHROMIUM,
    FIREFOX;

    String id() {
      return name().toLowerCase(Locale.ROOT);
    }
  }

  static boolean installed() {
    return Files.isDirectory(Installation.folder("browser"));
  }

  static Reply unavailable() {
    return Reply.fail(
        4,
        "browser.tools",
        "Extract the matching tessera-browsers archive into browser/ next to bin/.",
        List.of(Reply.command("version")));
  }

  @CommandDefinition(name = "install", description = "Download the matching browsers explicitly")
  @Reference.Effects({"download-browser", "install-os-packages-with-flag"})
  public static final class Install extends Action {
    @Argument(description = "Browser to install. Defaults to both")
    private @Nullable Engine engine;

    @Option(
        name = "with-deps",
        hasValue = false,
        description = "Also install OS packages, which may require administrator access")
    private boolean deps;

    @Override
    Reply run(CommandInvocation invocation) throws InterruptedException {
      if (!installed()) {
        return unavailable();
      }
      var args =
          new ArrayList<>(
              List.of(
                  Scratch.javaTool("java"),
                  "-cp",
                  Installation.library(Gson.class)
                      + File.pathSeparator
                      + Installation.jars("browser"),
                  "com.microsoft.playwright.CLI",
                  "install"));
      if (deps) {
        args.add("--with-deps");
      }
      var engines =
          Arrays.stream(Engine.values())
              .filter(choice -> engine == null || choice == engine)
              .map(Engine::id)
              .toList();
      args.addAll(engines);
      try (var work = Scratch.create("tessera-browsers-")) {
        var failure = work.run(args, work.folder(), 900);
        return failure.isEmpty()
            ? Reply.ok(engines, "Installed " + String.join(" and ", engines))
            : Reply.fail(4, "browser.install", failure, List.of());
      } catch (IOException failure) {
        return Reply.fail(4, "browser.install", failure.toString(), List.of());
      }
    }
  }
}
