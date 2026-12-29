package dev.nthings.tessera.cli;

import com.google.gson.GsonBuilder;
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

  static String skill() {
    try {
      return DocumentationGenerator.builder()
              .commandClass(Tessera.class)
              .programName("tessera")
              .format(DocFormat.SKILL)
              .generateSingle()
          + """

          ## Work on a Tessera application

          Begin with `tessera --json schema`. Inspect the command's inputs and effects before running it.
          Offline discovery reads the installed release, even when the current project cannot compile.

          1. Find a task with `tessera --json api "live dashboard"`.
          2. Read a complete consumer with `tessera --json examples show monitor`.
          3. Verify it with `tessera --json examples check monitor`. This runs only the shipped example.
          4. Check a signature with `tessera --json api Button.styles`. Quote wildcard queries.
          5. Pass a diagnostic as one argument to `tessera --json diagnose '[image-dimensions]'`.

          Use guide to publish the bundled two-page example offline. Use build for an application.
          Both publish into a dedicated directory and replace its previous Tessera output.
          Only use serve, build, routes, explain, inspect and styles on a trusted project.
          They launch Maven and a separate JVM. Use --resolve only to allow dependency downloads.
          Choose a named site with --target. After a successful build use --reuse only when you
          want the existing classes and assets. Run a fresh build to see newer source changes.

          Check authored CSS with styles. To compare computed values use inspect with --selector,
          --property and repeatable --width. It runs page scripts in a browser. Installation is explicit for
          browsers and system packages.
          For serve, read newline-delimited events until you stop the process.
          For finite commands read one JSON document from stdout. On success use data and next.
          On failure use error.code and error.next.
          Follow a suggested argument array directly without a shell.
          Resolve an ambiguous owner by the application's imports. Never guess between matches.
          """;
    } catch (CommandLineParserException failure) {
      throw new IllegalStateException(failure);
    }
  }
}
