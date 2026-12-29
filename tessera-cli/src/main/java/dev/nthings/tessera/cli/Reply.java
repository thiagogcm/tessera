package dev.nthings.tessera.cli;

import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// A single rendering boundary for commands and parser failures.
record Reply(
    int exit,
    String text,
    @Nullable Object data,
    @Nullable Problem error,
    List<List<String>> next) {
  record Problem(String code, String message, List<List<String>> next) {}

  private record Message(
      int v,
      String version,
      String revision,
      boolean ok,
      @Nullable Object data,
      @Nullable Problem error,
      List<List<String>> next) {}

  static Reply ok(Object data, String text) {
    return new Reply(0, text, data, null, List.of());
  }

  static Reply text(String text) {
    return ok(text, text);
  }

  static Reply fail(int exit, String code, String message, List<List<String>> next) {
    return new Reply(exit, message, null, new Problem(code, message, next), List.of());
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
    return new Reply(exit, text, data, error, List.copyOf(commands));
  }

  String json() {
    var build = Catalog.BUILD;
    return Catalog.JSON.toJson(
        new Message(1, build.version(), build.revision(), exit == 0, data, error, next));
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
