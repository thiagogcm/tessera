package dev.nthings.tessera.cli;

import com.google.gson.GsonBuilder;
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

  private record Input(
      String name, String kind, String type, boolean required, String description) {}

  private record Entry(
      List<String> path, String description, List<Input> inputs, List<String> effects) {}

  private record Schema(
      int version,
      List<Entry> commands,
      Map<Integer, String> exitCodes,
      List<List<String>> examples) {}

  static Reply schema() {
    var entries = new ArrayList<Entry>();
    collect(Tessera.class, List.of(), entries);
    var schema =
        new Schema(
            1,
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
                Reply.command("api", "Button.st*"),
                Reply.command("examples", "show", "monitor"),
                Reply.command("diagnose", "[image-dimensions]")));
    return Reply.ok(schema, new GsonBuilder().setPrettyPrinting().create().toJson(schema));
  }

  private static void collect(Class<?> type, List<String> parent, List<Entry> entries) {
    var definition = type.getAnnotation(CommandDefinition.class);
    var path = new ArrayList<>(parent);
    path.add(definition.name());
    var inputs = new ArrayList<Input>();
    for (Class<?> owner = type; owner != null; owner = owner.getSuperclass()) {
      for (var field : owner.getDeclaredFields()) {
        var argument = field.getAnnotation(Argument.class);
        var option = field.getAnnotation(Option.class);
        var list = field.getAnnotation(OptionList.class);
        String kind = field.getType().getSimpleName();
        if (argument != null) {
          inputs.add(
              new Input(
                  field.getName(), "argument", kind, argument.required(), argument.description()));
        } else if (list != null) {
          inputs.add(
              new Input(
                  "--" + list.name(),
                  "repeatable",
                  field.getGenericType().getTypeName(),
                  list.required(),
                  list.description()));
        } else if (option != null && option.visibility() != OptionVisibility.HIDDEN) {
          inputs.add(
              new Input(
                  "--" + option.name(),
                  option.hasValue() ? "option" : "flag",
                  kind,
                  option.required(),
                  option.description()));
        }
      }
    }
    var effects =
        type == Tessera.Check.class
            ? List.of("run-bundled-example", "write-temporary-files", "write-file-with-output")
            : List.<String>of();
    if (ProjectCommands.class.isAssignableFrom(type)) {
      effects =
          List.of(
              "build-maven-project",
              "execute-project-code",
              "write-build-files",
              "resolve-with-flag");
    }
    if (type == Tessera.Guide.class) {
      effects = List.of("run-bundled-example", "write-temporary-files", "publish-directory");
    } else if (type == ProjectCommands.Build.class) {
      effects = new ArrayList<>(effects);
      effects.add("publish-directory");
    }
    if (type == Serve.class) {
      effects = new ArrayList<>(effects);
      effects.addAll(List.of("listen-loopback", "watch-by-default", "stream-events"));
    }
    if (type == Inspect.class) {
      effects = new ArrayList<>(effects);
      effects.addAll(List.of("listen-loopback", "launch-browser", "execute-page-scripts"));
    } else if (type == Browsers.Install.class) {
      effects = List.of("download-browser", "install-os-packages-with-flag");
    }
    entries.add(new Entry(path, definition.description(), inputs, effects));
    for (Class<?> child : definition.groupCommands()) {
      collect(child, path, entries);
    }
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
