package dev.nthings.site.examples;

import com.sun.source.util.JavacTask;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.StandardLocation;
import javax.tools.ToolProvider;

/// One run of the compiler over some sources and the [Codebase] that they are about. What the
/// codebase depends on comes from the class path of this process.
final class Compilation implements AutoCloseable {
  final DiagnosticCollector<JavaFileObject> problems = new DiagnosticCollector<>();
  final JavacTask task;

  private final Codebase codebase;
  private final StandardJavaFileManager manager;
  private final JdkSources jdk;

  Compilation(Codebase codebase, List<JavaFileObject> sources) {
    this.codebase = codebase;
    var compiler = compiler();
    manager = compiler.getStandardFileManager(problems, null, StandardCharsets.UTF_8);
    try {
      manager.setLocationFromPaths(StandardLocation.CLASS_PATH, classPath());
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    jdk = new JdkSources(compiler);
    var options = List.of("-proc:none", "-implicit:none", "-Xprefer:source", "-Xmaxerrs", "9999");
    task =
        (JavacTask)
            compiler.getTask(null, codebase.over(manager), problems, options, null, sources);
  }

  /// Describes what the sources name, once the task has analyzed them. The parameters are those of
  /// [Describer].
  Describer describer(Map<String, String> guides, String files, Set<String> examples) {
    return new Describer(task, codebase, jdk, guides, files, examples);
  }

  /// What this program runs with, which Maven keeps in a class loader of its own.
  private static List<Path> classPath() {
    if (Compilation.class.getClassLoader() instanceof URLClassLoader loader) {
      return Arrays.stream(loader.getURLs())
          .map(url -> Path.of(URI.create(url.toString())))
          .toList();
    }
    return Arrays.stream(System.getProperty("java.class.path").split(File.pathSeparator))
        .map(Path::of)
        .toList();
  }

  static JavaCompiler compiler() {
    return Objects.requireNonNull(
        ToolProvider.getSystemJavaCompiler(), "Compiling the code of a project needs a JDK");
  }

  @Override
  public void close() throws IOException {
    try (manager;
        jdk) {
      // Both close, even when one of them fails.
    }
  }
}
