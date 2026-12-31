package dev.nthings.tessera.cli.protocol;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/// A trusted project root and the site selected in its `tessera.properties`. A project is reusable
/// when its commands accept `--reuse`, because its build leaves the classes in place.
public record Project(Path root, String target, boolean reusable) {
  /// A complete command line for the same project and site.
  public List<String> command(String... arguments) {
    var argv = new ArrayList<>(Reply.command(arguments));
    argv.addAll(List.of("--project", root.toString()));
    if (!target.isEmpty()) {
      argv.addAll(List.of("--target", target));
    }
    return List.copyOf(argv);
  }

  /// The folder of a module that holds build outputs. Inspection outputs carry source locations and
  /// stay apart from release outputs.
  public static String outputs(boolean sources) {
    return sources ? "target/inspection" : "target";
  }
}
