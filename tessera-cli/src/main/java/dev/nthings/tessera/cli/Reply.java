package dev.nthings.tessera.cli;

import dev.nthings.tessera.diagnostic.Diagnostic;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// A single rendering boundary for commands and parser failures.
record Reply(
    int exit,
    String text,
    @Nullable Object data,
    @Nullable Problem error,
    List<List<String>> next,
    List<?> diagnostics) {
  record Problem(String code, String message, List<List<String>> next) {}

  private record Message(
      int v,
      String version,
      String revision,
      boolean ok,
      @Nullable Object data,
      @Nullable Problem error,
      List<List<String>> next,
      List<?> diagnostics) {}

  static Reply ok(Object data, String text) {
    return new Reply(0, text, data, null, List.of(), List.of());
  }

  static Reply text(String text) {
    return ok(text, text);
  }

  static Reply fail(int exit, String code, String message, List<List<String>> next) {
    return new Reply(exit, message, null, new Problem(code, message, next), List.of(), List.of());
  }

  static Reply usage(String message) {
    return fail(2, "cli.usage", message, List.of(command("schema")));
  }

  static List<String> command(String... arguments) {
    var argv = new ArrayList<>(List.of("tessera", "--json"));
    argv.addAll(List.of(arguments));
    return List.copyOf(argv);
  }

  Reply then(List<String> argv) {
    var commands = new ArrayList<>(next);
    commands.add(argv);
    return new Reply(exit, text, data, error, List.copyOf(commands), diagnostics);
  }

  // Keep the worker envelope readable even if the project's class path lacks Tessera.
  // Use the original diagnostics for structured output, preserving the order of errors and
  // warnings.
  Reply withDiagnostics(List<Diagnostic> issues) {
    if (issues.isEmpty()) {
      return this;
    }
    String rendered = text;
    if (error == null || !error.code().equals("site.invalid")) {
      var lines = new StringBuilder(text.stripTrailing());
      issues.forEach(issue -> lines.append('\n').append(issue.format()));
      rendered = lines.toString();
    }
    return new Reply(exit, rendered, data, error, next, issues);
  }

  Reply explainFailure(String context) {
    if (error == null) {
      return this;
    }
    var problem = new Problem(error.code(), context + error.message(), error.next());
    return new Reply(exit, context + text, data, problem, next, diagnostics);
  }

  String json() {
    var build = Catalog.BUILD;
    return Catalog.JSON.toJson(
        new Message(
            1, build.version(), build.revision(), exit == 0, data, error, next, diagnostics));
  }

  String human() {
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
