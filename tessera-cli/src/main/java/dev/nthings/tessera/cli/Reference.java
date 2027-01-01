package dev.nthings.tessera.cli;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import dev.nthings.tessera.cli.protocol.JourneyLanguage;
import dev.nthings.tessera.cli.protocol.Packaged;
import dev.nthings.tessera.cli.protocol.Reply;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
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
      List<String> choices,
      List<String> excludes,
      List<String> defaults) {}

  private record Entry(
      List<String> path, String description, List<Input> inputs, List<String> effects) {}

  private record Schema(
      int version,
      List<Entry> commands,
      Map<Integer, String> exitCodes,
      List<List<String>> examples) {}

  private record JourneyGuide(
      Entry command,
      String instructions,
      JsonElement example,
      Map<String, List<String>> actions,
      String observations,
      Map<String, List<String>> preferences,
      List<String> states,
      List<String> checkpointProperties,
      List<String> pointers,
      String timeoutMs,
      String requests) {}

  private static final String PLAN =
      """
      {
        "width": 390, "height": 844, "density": 2,
        "scheme": "dark", "motion": "reduce", "forcedColors": "none",
        "steps": [
          {"action": "waitVisible", "selector": "h1"},
          {"action": "measure", "selector": "h1"},
          {"action": "checkpoint", "name": "heading", "selector": "h1", "properties": ["focused"]},
          {"action": "reveal", "selector": "h1"},
          {"action": "waitState", "selector": "h1", "state": "inViewport", "value": "true"},
          {"action": "compare", "name": "heading"}
        ]
      }
      """;

  /// The guide of the command that a phrase such as `prepare snapshot` asks about.
  static Optional<Reply> task(String query) {
    var words = new HashSet<>(Arrays.asList(query.toLowerCase(Locale.ROOT).split("[^a-z0-9.@]+")));
    if (words.contains("journey")) {
      return Optional.of(journey());
    }
    if (words.contains("profile") || words.contains("fps")) {
      return Optional.of(
          Reply.ok(
                  describe(Profile.class),
                  "Use a release snapshot for repeatable measurements. Compare animation intervals, canvas writes and worker replies separately. Display refresh and GPU time are unavailable.")
              .then(Reply.command("profile", "/", "--duration", "5s")));
    }
    if (words.contains("snapshot")) {
      boolean release = words.contains("build") || words.contains("release");
      if (release || words.contains("prepare") || words.contains("reuse")) {
        return Optional.of(snapshot(release));
      }
    }
    if (words.contains("inspect")) {
      if (words.contains("keyboard") || words.contains("focus")) {
        return Optional.of(inspect("--press", "Tab"));
      }
      if (words.contains("layout")) {
        return Optional.of(inspect("--selector", "main", "--layout"));
      }
      if (words.contains("accessibility")) {
        return Optional.of(inspect("--accessibility"));
      }
    }
    return Optional.empty();
  }

  private static Reply journey() {
    var guide =
        new JourneyGuide(
            describe(Journey.class),
            "Save example as journey.json. Validate with tessera journey / --snapshot ID --plan journey.json. Review and pass --run to execute.",
            JsonParser.parseString(PLAN),
            JourneyLanguage.actions(),
            "measure reads bounds, viewport intersection, clipping and scroll offsets without"
                + " scrolling. Use reveal to scroll and waitState inViewport=true to require"
                + " positive area after clipping. waitDecoded awaits image decoding. waitAccessible"
                + " checks the exact computed role and name. checkpoint saves named properties"
                + " locally. compare reuses the selector and reports equality only. pointerDown"
                + " presses the visible middle of a target. pointerMove, pointerUp and"
                + " pointerCancel continue that gesture, also after a viewport step. A touch needs"
                + " Chromium, and only a touch can be cancelled. Use resource"
                + " (for example search.image, or sum:lib/add.wasm for a file of the worker sum)"
                + " from data.resources or path for a local file. Network events give startedStep, completedStep, publishedBytes and"
                + " encodedBodyBytes. Null means unavailable.",
            JourneyLanguage.PREFERENCES,
            JourneyLanguage.STATES,
            JourneyLanguage.PROPERTIES,
            JourneyLanguage.POINTERS,
            "Per wait, 1 to 30000. Default 10000.",
            "Choose one resource ID on the route or an exact local path without a query. Use 400 to"
                + " 599 for failOnce and 100 to 599 for waitRequest.");
    return Reply.ok(
            guide,
            guide.instructions()
                + "\n"
                + PLAN
                + guide.actions()
                + "\n"
                + guide.observations()
                + "\nCheckpoint properties "
                + guide.checkpointProperties())
        .then(Reply.command("prepare"));
  }

  private static Reply snapshot(boolean release) {
    return Reply.ok(
            describe(release ? ProjectCommands.Build.class : Prepare.class),
            "Use build --sizes for the exact release or prepare for authoring evidence. Pass data.snapshot.id to inspect, profile, journey or serve with --snapshot.")
        .then(release ? Reply.command("build", "--sizes") : Reply.command("prepare"));
  }

  private static Reply inspect(String... options) {
    var command = new ArrayList<>(List.of("inspect", "/"));
    command.addAll(List.of(options));
    return Reply.ok(
            describe(Inspect.class),
            "Choose the route in your trusted project and inspect it in a browser.")
        .then(Reply.command(command.toArray(String[]::new)));
  }

  private static Entry describe(Class<?> command) {
    var entries = new ArrayList<Entry>();
    collect(command, List.of("tessera"), entries);
    return entries.getFirst();
  }

  static Reply schema() {
    var entries = new ArrayList<Entry>();
    collect(Tessera.class, List.of(), entries);
    var schema =
        new Schema(
            2,
            entries,
            new TreeMap<>(
                Map.of(
                    0, "success",
                    1, "unexpected failure",
                    2, "invalid arguments",
                    3, "missing or ambiguous target",
                    4, "failed check")),
            List.of(
                Reply.command("api", "live dashboard"),
                Reply.command("api", "prepare snapshot"),
                Reply.command("api", "journey"),
                Reply.command("api", "Button.st*"),
                Reply.command("examples", "show", "monitor"),
                Reply.command("examples", "create", "checkout"),
                Reply.command("diagnose", "[image-dimensions]")));
    return Reply.ok(schema, Packaged.JSON.newBuilder().setPrettyPrinting().create().toJson(schema));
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
                  choices(field.getType()),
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
                  choices(field.getType()),
                  Arrays.stream(option.exclusiveWith()).map(n -> "--" + n).toList(),
                  List.of(option.defaultValue())));
        }
      }
    }
    entries.add(new Entry(path, definition.description(), inputs, effects));
    for (Class<?> child : definition.groupCommands()) {
      collect(child, path, entries);
    }
  }

  // Aesh accepts the constants of an enum in lower case.
  private static List<String> choices(Class<?> type) {
    var constants = type.getEnumConstants();
    return constants == null
        ? List.of()
        : Arrays.stream(constants).map(c -> ((Enum<?>) c).name().toLowerCase(Locale.ROOT)).toList();
  }

  // A parser error can precede command construction. Offer a retry that keeps each option naming a
  // conflict and drops the ones it excludes, so a pinned snapshot stays pinned.
  static Reply invalid(String[] args, String message) {
    var retry = new ArrayList<>(List.of(args));
    retry.remove("--json");
    if (retry.isEmpty()) {
      return Reply.usage(message);
    }
    var commands = new ArrayList<Entry>();
    collect(Tessera.class, List.of(), commands);
    var inputs =
        commands.stream()
            .filter(entry -> entry.path().equals(List.of("tessera", retry.getFirst())))
            .flatMap(entry -> entry.inputs().stream())
            .toList();
    boolean changed = false;
    for (var input : inputs) {
      if (retry.stream()
          .anyMatch(arg -> arg.equals(input.name()) || arg.startsWith(input.name() + "="))) {
        for (var other : inputs) {
          changed |= input.excludes().contains(other.name()) && drop(retry, other);
        }
      }
    }
    return changed
        ? Reply.fail(2, "cli.usage", message, List.of(Reply.command(retry.toArray(String[]::new))))
        : Reply.usage(message);
  }

  private static boolean drop(List<String> argv, Input option) {
    boolean changed = argv.removeIf(arg -> arg.startsWith(option.name() + "="));
    int i = argv.indexOf(option.name());
    if (i < 0) {
      return changed;
    }
    int end = option.kind().equals("flag") ? i + 1 : Math.min(i + 2, argv.size());
    argv.subList(i, end).clear();
    return true;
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
