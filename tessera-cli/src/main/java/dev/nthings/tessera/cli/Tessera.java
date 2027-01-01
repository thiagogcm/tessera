package dev.nthings.tessera.cli;

import dev.nthings.tessera.cli.catalog.Catalog;
import dev.nthings.tessera.cli.catalog.Example;
import dev.nthings.tessera.cli.catalog.ExampleCheck;
import dev.nthings.tessera.cli.catalog.Investigation;
import dev.nthings.tessera.cli.catalog.Lookup;
import dev.nthings.tessera.cli.catalog.Rules;
import dev.nthings.tessera.cli.protocol.Packaged;
import dev.nthings.tessera.cli.protocol.Reply;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import javax.tools.ToolProvider;
import org.aesh.command.AeshCommandRuntimeBuilder;
import org.aesh.command.CommandDefinition;
import org.aesh.command.CommandNotFoundException;
import org.aesh.command.HelpFeature;
import org.aesh.command.impl.registry.AeshCommandRegistryBuilder;
import org.aesh.command.invocation.CommandInvocation;
import org.aesh.command.option.Argument;
import org.aesh.command.option.Option;
import org.aesh.command.parser.CommandLineParserException;
import org.aesh.command.validator.CommandValidatorException;
import org.aesh.command.validator.OptionValidatorException;
import org.aesh.util.completer.ShellCompletionGenerator.ShellType;
import org.jspecify.annotations.Nullable;

@CommandDefinition(
    name = "tessera",
    description = "Find Tessera APIs, publish sites and inspect trusted projects",
    groupCommands = {
      Tessera.Api.class,
      Tessera.Examples.class,
      Tessera.Diagnose.class,
      ProjectCommands.Build.class,
      Prepare.class,
      Tessera.Guide.class,
      Serve.class,
      Inspect.class,
      Profile.class,
      Journey.class,
      Browsers.class,
      ProjectCommands.Routes.class,
      ProjectCommands.Explain.class,
      ProjectCommands.Styles.class,
      Tessera.Schema.class,
      Tessera.Skill.class,
      Tessera.Completion.class,
      Tessera.Doctor.class,
      Tessera.Version.class
    })
public final class Tessera extends Action {
  @Option(
      name = "json",
      hasValue = false,
      description = "Write versioned JSON to stdout, one event per line for serve")
  private boolean json;

  static final ScopedValue<Consumer<Reply>> EVENTS = ScopedValue.newInstance();

  public static void main(String... args) {
    var cli = new Tessera();
    var result =
        ScopedValue.where(EVENTS, event -> write(event, cli.json || machineMode(args)))
            .call(() -> cli.invoke(args));
    // A parser failure can happen before Aesh populates the root options.
    write(result, cli.json || machineMode(args));
    System.exit(result.exit());
  }

  private static boolean machineMode(String[] args) {
    return args.length > 0 && args[0].equals("--json");
  }

  private static void write(Reply result, boolean machine) {
    if (machine) {
      System.out.writeBytes(
          (result.json() + "\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
      System.out.flush();
    } else {
      (result.exit() == 0 ? System.out : System.err).println(result.human());
    }
  }

  private Reply invoke(String[] args) {
    try {
      var registry =
          AeshCommandRegistryBuilder.<CommandInvocation>builder()
              .helpDefaults(EnumSet.of(HelpFeature.FAIL_ON_DUPLICATE_OPTIONS))
              .command(this)
              .create();
      try (var runtime =
          AeshCommandRuntimeBuilder.<CommandInvocation>builder()
              .commandRegistry(registry)
              .argumentFiles(false)
              .ansiColors(false)
              .build()) {
        // Pretokenized argv avoids shell evaluation and the runner's file-writing meta-commands.
        var execution = runtime.buildExecutor("tessera", args).getExecutions().getFirst();
        execution.execute();
        return ((Action) execution.getCommand()).reply();
      }
    } catch (CommandLineParserException
        | CommandNotFoundException
        | OptionValidatorException
        | CommandValidatorException failure) {
      return Reference.invalid(args, failure.getMessage());
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      return Reply.fail(1, "cli.interrupted", "Interrupted", List.of());
    } catch (Exception failure) {
      return Reply.fail(1, "cli.failure", failure.toString(), List.of(Reply.command("doctor")));
    }
  }

  @CommandDefinition(
      name = "guide",
      description = "Publish the bundled two-page guide offline, without reading a project")
  @Reference.Effects({"run-bundled-example", "write-temporary-files", "publish-directory"})
  public static final class Guide extends Action {
    @Option(
        name = "output",
        defaultValue = "target/guide",
        description = "Dedicated directory, defaults to target/guide")
    private String output = "target/guide";

    @Override
    Reply run(CommandInvocation invocation) throws InterruptedException {
      return ExampleCheck.guide(output);
    }
  }

  @CommandDefinition(
      name = "version",
      description = "Show the installed Tessera release and source revision")
  public static final class Version extends Action {
    @Override
    Reply run(CommandInvocation invocation) {
      var build = Packaged.BUILD;
      return Reply.ok(build, "Tessera " + build.version() + " (" + build.revision() + ")");
    }
  }

  @CommandDefinition(name = "doctor", description = "Check the local JDK and packaged API index")
  public static final class Doctor extends Action {
    @Override
    Reply run(CommandInvocation invocation) {
      if (ToolProvider.getSystemJavaCompiler() == null) {
        return Reply.fail(
            4, "jdk.missingCompiler", "Set JAVA_HOME to a full JDK 25 installation.", List.of());
      }
      int count = Catalog.types().size();
      return Reply.ok(
          Map.of("java", Runtime.version().toString(), "types", count),
          "JDK " + Runtime.version() + " · " + count + " indexed types");
    }
  }

  @CommandDefinition(
      name = "schema",
      description = "Describe commands, arguments, effects and recovery")
  public static final class Schema extends Action {
    @Override
    Reply run(CommandInvocation invocation) {
      return Reference.schema();
    }
  }

  @CommandDefinition(name = "skill", description = "Print a Markdown skill for coding agents")
  public static final class Skill extends Action {
    @Override
    Reply run(CommandInvocation invocation) {
      return Reply.text(Packaged.source("skills/tessera/SKILL.md"));
    }
  }

  @CommandDefinition(name = "completion", description = "Print a static shell completion script")
  public static final class Completion extends Action {
    @Argument(required = true, description = "bash, zsh, fish or pwsh")
    private @Nullable ShellType shell;

    @Override
    Reply run(CommandInvocation invocation) {
      return Reply.text(Reference.completion(Objects.requireNonNull(shell)));
    }
  }

  @CommandDefinition(
      name = "api",
      description = "Find a task, exported type, member or signature prefix")
  public static final class Api extends Action {
    @Argument(description = "Task phrase, Type.member, Type.prefix* or *.member")
    private String query = "";

    @Option(
        name = "offset",
        defaultValue = "0",
        description = "Start at this zero-based result number")
    private int offset;

    @Override
    Reply run(CommandInvocation invocation) {
      return Reference.task(query).orElseGet(() -> Lookup.find(query.strip(), offset));
    }
  }

  @CommandDefinition(
      name = "diagnose",
      description = "Find fixes by code or pasted diagnostic, or list all rules")
  public static final class Diagnose extends Action {
    @Argument(description = "Rule code or formatted diagnostic")
    private String diagnostic = "";

    @Override
    Reply run(CommandInvocation invocation) {
      return Rules.lookup(diagnostic.strip());
    }
  }

  @CommandDefinition(
      name = "examples",
      description = "Explore the Java examples bundled with this release",
      groupCommands = {ListExamples.class, Show.class, Check.class, Create.class})
  public static final class Examples extends Action {}

  @CommandDefinition(
      name = "create",
      description =
          "Create an editable latency chart, live entry and browser journey in a new directory")
  @Reference.Effects({"create-project-directory", "write-example-files"})
  public static final class Create extends Action {
    @Argument(required = true, description = "New project directory under an existing parent")
    private String directory = "";

    @Override
    Reply run(CommandInvocation invocation) {
      return Investigation.create(directory);
    }
  }

  @CommandDefinition(name = "list", description = "List tasks and example names")
  public static final class ListExamples extends Action {
    @Override
    Reply run(CommandInvocation invocation) {
      return Example.list();
    }
  }

  @CommandDefinition(name = "show", description = "Show Java source and usage guidance")
  public static final class Show extends Action {
    @Argument(required = true, description = "Example name or rejected for common Java mistakes")
    private String name = "";

    @Override
    Reply run(CommandInvocation invocation) {
      return Example.show(name);
    }
  }

  @CommandDefinition(
      name = "check",
      description = "Compile and run the bundled examples on both Java paths")
  @Reference.Effects({"run-bundled-example", "write-temporary-files", "write-file-with-output"})
  public static final class Check extends Action {
    @Argument(required = true, description = "Example name, static or live")
    private String name = "";

    @Option(name = "output", description = "Save the Inspect example's HTML to a new file")
    private String output = "";

    @Override
    Reply run(CommandInvocation invocation) throws InterruptedException {
      return ExampleCheck.run(name, output);
    }
  }
}
