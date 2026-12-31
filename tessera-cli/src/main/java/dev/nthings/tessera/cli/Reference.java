package dev.nthings.tessera.cli;

import com.google.gson.GsonBuilder;
import dev.nthings.tessera.cli.protocol.Reply;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.aesh.command.CommandDefinition;
import org.aesh.command.DocFormat;
import org.aesh.command.option.Argument;
import org.aesh.command.option.Option;
import org.aesh.command.option.OptionList;
import org.aesh.command.option.OptionVisibility;
import org.aesh.command.parser.CommandLineParserException;
import org.aesh.util.completer.ShellCompletionGenerator;
import org.aesh.util.completer.ShellCompletionGenerator.ShellType;
import org.aesh.util.doc.DocumentationGenerator;

/// Describe the same annotated command tree that Aesh parses. Keep this format independent of the
/// parser's internal representations.
final class Reference {
  private Reference() {}

  @java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)
  @java.lang.annotation.Target(java.lang.annotation.ElementType.TYPE)
  @interface Effects {
    String[] value();
  }

  private record Input(
      String name,
      String kind,
      String type,
      boolean required,
      String description,
      List<String> excludes,
      List<String> defaults) {}

  private record Entry(
      List<String> path, String description, List<Input> inputs, List<String> effects) {}

  private record Schema(
      int version,
      List<Entry> commands,
      Map<Integer, String> exitCodes,
      List<List<String>> examples) {}

  static Reply journey() {
    var entries = new ArrayList<Entry>();
    collect(Journey.class, List.of("tessera"), entries);
    var example =
        Map.of(
            "width",
            390,
            "height",
            844,
            "density",
            2,
            "scheme",
            "dark",
            "motion",
            "reduce",
            "forcedColors",
            "none",
            "steps",
            List.of(
                Map.of("action", "waitVisible", "selector", "h1"),
                Map.of("action", "measure", "selector", "h1"),
                Map.of(
                    "action",
                    "checkpoint",
                    "name",
                    "heading",
                    "selector",
                    "h1",
                    "properties",
                    List.of("focused")),
                Map.of("action", "reveal", "selector", "h1"),
                Map.of(
                    "action",
                    "waitState",
                    "selector",
                    "h1",
                    "state",
                    "inViewport",
                    "value",
                    "true"),
                Map.of("action", "compare", "name", "heading")));
    var actions = dev.nthings.tessera.cli.browser.JourneyPlan.actions();
    var observations =
        "measure reads bounds, viewport intersection, clipping and scroll offsets without scrolling. "
            + "Use reveal to scroll and waitState inViewport=true to require positive area after clipping. "
            + "waitDecoded awaits image decoding. waitAccessible checks the exact computed role and name. "
            + "checkpoint saves named properties locally. compare reuses the selector and reports equality only. "
            + "Use resource (for example search.image or search.index) from data.resources or path for a local file. "
            + "Network events give startedStep, completedStep, publishedBytes and encodedBodyBytes. Null means unavailable.";
    var guidance =
        "Save example as journey.json. Validate with tessera journey / --snapshot ID --plan journey.json. Review and pass --run to execute.";
    return Reply.ok(
            Map.of(
                "command",
                entries.getFirst(),
                "instructions",
                guidance,
                "example",
                example,
                "actions",
                actions,
                "observations",
                observations,
                "preferences",
                Map.of(
                    "scheme",
                    List.of("dark", "light"),
                    "motion",
                    List.of("reduce", "no-preference"),
                    "forcedColors",
                    List.of("active", "none")),
                "states",
                dev.nthings.tessera.cli.browser.JourneyPlan.STATES,
                "checkpointProperties",
                dev.nthings.tessera.cli.browser.JourneyPlan.PROPERTIES,
                "timeoutMs",
                "Per wait, 1 to 30000. Default 10000.",
                "requests",
                "Choose one resource ID on the route or an exact local path without a query. Use 400–599 for failOnce and 100–599 for waitRequest."),
            guidance
                + "\n"
                + new GsonBuilder().setPrettyPrinting().create().toJson(example)
                + "\n"
                + actions
                + "\n"
                + observations
                + "\nCheckpoint properties "
                + dev.nthings.tessera.cli.browser.JourneyPlan.PROPERTIES)
        .then(Reply.command("prepare"));
  }

  static Reply snapshot(boolean release) {
    var entries = new ArrayList<Entry>();
    collect(release ? ProjectCommands.Build.class : Prepare.class, List.of("tessera"), entries);
    return Reply.ok(
            entries.getFirst(),
            "Use build --sizes for the exact release or prepare for authoring evidence. Pass data.snapshot.id to inspect, journey or serve with --snapshot.")
        .then(release ? Reply.command("build", "--sizes") : Reply.command("prepare"));
  }

  static Reply inspect(String... options) {
    var entries = new ArrayList<Entry>();
    collect(Inspect.class, List.of("tessera"), entries);
    var command = new ArrayList<>(Reply.command("inspect", "/"));
    command.addAll(List.of(options));
    return Reply.ok(
            entries.getFirst(),
            "Choose the route in your trusted project and inspect it in a browser.")
        .then(List.copyOf(command));
  }

  static Reply schema() {
    var entries = new ArrayList<Entry>();
    collect(Tessera.class, List.of(), entries);
    var schema =
        new Schema(
            2,
            entries,
            Map.of(
                0,
                "success",
                1,
                "unexpected failure",
                2,
                "invalid arguments",
                3,
                "missing or ambiguous target",
                4,
                "failed check"),
            List.of(
                Reply.command("api", "live dashboard"),
                Reply.command("api", "prepare snapshot"),
                Reply.command("api", "journey"),
                Reply.command("api", "Button.st*"),
                Reply.command("examples", "show", "monitor"),
                Reply.command("examples", "create", "checkout"),
                Reply.command("diagnose", "[image-dimensions]")));
    return Reply.ok(schema, new GsonBuilder().setPrettyPrinting().create().toJson(schema));
  }

  private static void collect(Class<?> type, List<String> parent, List<Entry> entries) {
    var definition = type.getAnnotation(CommandDefinition.class);
    var path = new ArrayList<>(parent);
    path.add(definition.name());
    var inputs = new ArrayList<Input>();
    var effects = new ArrayList<String>();
    for (Class<?> owner = type; owner != null; owner = owner.getSuperclass()) {
      var declared = owner.getDeclaredAnnotation(Effects.class);
      if (declared != null) {
        effects.addAll(0, List.of(declared.value()));
      }
      for (var field : owner.getDeclaredFields()) {
        var argument = field.getAnnotation(Argument.class);
        var option = field.getAnnotation(Option.class);
        var list = field.getAnnotation(OptionList.class);
        String kind = field.getType().getSimpleName();
        if (argument != null) {
          inputs.add(
              new Input(
                  field.getName(),
                  "argument",
                  kind,
                  argument.required(),
                  argument.description(),
                  List.of(),
                  List.of()));
        } else if (list != null) {
          inputs.add(
              new Input(
                  "--" + list.name(),
                  "repeatable",
                  field.getGenericType().getTypeName(),
                  list.required(),
                  list.description(),
                  List.of(),
                  List.of(list.defaultValue())));
        } else if (option != null && option.visibility() != OptionVisibility.HIDDEN) {
          inputs.add(
              new Input(
                  "--" + option.name(),
                  option.hasValue() ? "option" : "flag",
                  kind,
                  option.required(),
                  option.description(),
                  java.util.Arrays.stream(option.exclusiveWith()).map(n -> "--" + n).toList(),
                  List.of(option.defaultValue())));
        }
      }
    }
    entries.add(new Entry(path, definition.description(), inputs, effects));
    for (Class<?> child : definition.groupCommands()) {
      collect(child, path, entries);
    }
  }

  // A parser error can precede command construction. Offer a valid retry for conflicting
  // flags while retaining the user's project, target and offline behavior.
  static Reply invalid(String[] args, String message) {
    var retry = new ArrayList<>(List.of(args));
    retry.remove("--json");
    if (retry.isEmpty()) {
      return Reply.usage(message);
    }
    var commands = new ArrayList<Entry>();
    collect(Tessera.class, List.of(), commands);
    for (var entry : commands) {
      if (entry.path().size() != 2 || !entry.path().getLast().equals(retry.getFirst())) {
        continue;
      }
      boolean changed = false;
      for (var input : entry.inputs()) {
        if (input.excludes().stream().noneMatch(retry::contains)) {
          continue;
        }
        if (input.kind().equals("flag")) {
          if (retry.contains(input.name())) {
            changed |= retry.removeAll(input.excludes());
          }
        } else {
          changed |= retry.removeIf(arg -> arg.startsWith(input.name() + "="));
          int i = retry.indexOf(input.name());
          // A CSS custom property such as --control-font-size is itself a value.
          if (i >= 0
              && i + 1 < retry.size()
              && entry.inputs().stream()
                  .noneMatch(option -> option.name().equals(retry.get(i + 1)))) {
            retry.subList(i, i + 2).clear();
            changed = true;
          }
        }
      }
      if (changed) {
        return Reply.fail(
            2, "cli.usage", message, List.of(Reply.command(retry.toArray(String[]::new))));
      }
    }
    return Reply.usage(message);
  }

  static String completion(ShellType shell) {
    try {
      return ShellCompletionGenerator.generate(shell, Tessera.class, "tessera");
    } catch (CommandLineParserException e) {
      throw new IllegalStateException(e);
    }
  }

  static void writeTools(Path directory) throws IOException {
    var scripts = Files.createDirectories(directory.resolve("completions"));
    for (var shell : ShellType.values()) {
      var name =
          switch (shell) {
            case BASH -> "tessera.bash";
            case ZSH -> "_tessera";
            case FISH -> "tessera.fish";
            case PWSH -> "tessera.ps1";
          };
      Files.writeString(scripts.resolve(name), completion(shell));
    }
    var docs = Files.createDirectories(directory.resolve("skills/tessera/references"));
    try {
      DocumentationGenerator.builder()
          .commandClass(Tessera.class)
          .programName("tessera")
          .format(DocFormat.MARKDOWN)
          .outputDir(docs.toFile())
          .generate();
    } catch (CommandLineParserException e) {
      throw new IllegalStateException(e);
    }
  }
}
