package dev.nthings.tessera.cli.protocol;

import dev.nthings.tessera.diagnostic.Diagnostic;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/// A single rendering boundary for commands and parser failures.
public record Reply(
    int exit,
    String text,
    @Nullable Object data,
    @Nullable Problem error,
    List<List<String>> next,
    List<?> diagnostics,
    List<Image> images) {
  /// What the Web Image compiler decided for one entry.
  public record Image(String entry, String action, String reason) {
    /// Reads a line such as `search rebuild missing image`.
    static Image parse(String line) {
      var parts = line.split(" ", 3);
      return new Image(parts[0], parts[1], parts[2]);
    }
  }

  public Reply withImages(List<Image> decisions) {
    var lines =
        decisions.stream()
            .map(i -> "Web Image " + String.join(" ", i.entry, i.action, i.reason) + "\n")
            .collect(Collectors.joining());
    return new Reply(exit, lines + text, data, error, next, diagnostics, decisions);
  }

  public record Problem(String code, String message, List<List<String>> next) {}

  private record Message(
      int v,
      String version,
      String revision,
      boolean ok,
      @Nullable Object data,
      @Nullable Problem error,
      List<List<String>> next,
      List<?> diagnostics,
      List<Image> images) {}

  public static Reply ok(Object data, String text) {
    return new Reply(0, text, data, null, List.of(), List.of(), List.of());
  }

  public static Reply text(String text) {
    return ok(text, text);
  }

  public static Reply fail(int exit, String code, String message, List<List<String>> next) {
    return new Reply(
        exit, message, null, new Problem(code, message, next), List.of(), List.of(), List.of());
  }

  public static Reply usage(String message) {
    return fail(2, "cli.usage", message, List.of(command("schema")));
  }

  public static List<String> command(String... arguments) {
    var argv = new ArrayList<>(List.of("tessera", "--json"));
    argv.addAll(List.of(arguments));
    return List.copyOf(argv);
  }

  public Reply then(List<String> argv) {
    var commands = new ArrayList<>(next);
    commands.add(argv);
    return new Reply(exit, text, data, error, List.copyOf(commands), diagnostics, images);
  }

  // Keep the worker envelope readable even if the project's class path lacks Tessera.
  /// Attaches compilation issues in their original order and lists them in the text.
  public Reply withDiagnostics(List<Diagnostic> issues) {
    var lines = new StringBuilder(text.stripTrailing());
    issues.forEach(issue -> lines.append('\n').append(issue.format()));
    return new Reply(exit, lines.toString(), data, error, next, issues, images);
  }

  public Reply explainFailure(String context) {
    if (error == null) {
      return this;
    }
    var problem = new Problem(error.code(), context + error.message(), error.next());
    return new Reply(exit, context + text, data, problem, next, diagnostics, images);
  }

  public String json() {
    var build = Packaged.BUILD;
    return Packaged.JSON.toJson(
        new Message(
            1,
            build.version(),
            build.revision(),
            exit == 0,
            data,
            error,
            next,
            diagnostics,
            images));
  }

  public String human() {
    var lines = new StringBuilder(text.stripTrailing());
    for (var command : error == null ? next : error.next()) {
      lines.append("\n  tessera");
      for (var arg : command.subList(2, command.size())) {
        lines
            .append(' ')
            .append(arg.matches("[A-Za-z0-9_.-]+") ? arg : "'" + arg.replace("'", "'\\''") + "'");
      }
    }
    return lines.toString();
  }
}
