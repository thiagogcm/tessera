package dev.nthings.tessera.cli.publication;

import com.google.gson.JsonElement;
import com.google.gson.JsonSerializationContext;
import com.google.gson.JsonSerializer;
import dev.nthings.tessera.cli.protocol.Packaged;
import dev.nthings.tessera.diagnostic.SourceLocation.CallSite;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/// Adds the project path of the Java file to each call site in a report. Only names a file that is
/// the single match for its package beneath the project root. Neither class loading nor a
/// repository-wide file search is needed.
public final class ProjectSources implements JsonSerializer<CallSite> {
  private final Map<String, String> paths;

  private ProjectSources(Map<String, String> paths) {
    this.paths = paths;
  }

  /// The path below the root of each Java file whose package-qualified name is unique in the root
  /// module, its child modules and the modules that built the class path.
  public static Map<String, String> capture(Path root, List<String> classpath) {
    var modules = new LinkedHashSet<Path>();
    modules.add(root);
    for (String entry : classpath) {
      var directory = root.resolve(entry).normalize().getParent();
      if (directory != null && directory.endsWith("target") && directory.getParent() != null) {
        modules.add(directory.getParent());
      }
    }
    try (var children = Files.list(root)) {
      children.filter(dir -> Files.isRegularFile(dir.resolve("pom.xml"))).forEach(modules::add);
    } catch (IOException unavailable) {
      // A read-only worker may have access only to the supplied class path.
    }
    var paths = new TreeMap<String, String>();
    for (var module : modules) {
      var source = module.resolve("src/main/java");
      if (!source.startsWith(root) || !Files.isDirectory(source)) {
        continue;
      }
      try (var files = Files.walk(source)) {
        files
            .filter(p -> p.toString().endsWith(".java") && Files.isRegularFile(p))
            .forEach(file ->
                paths.merge(
                    portable(source.relativize(file)),
                    portable(root.relativize(file)),
                    (a, b) -> ""));
      } catch (IOException | UncheckedIOException failure) {
        // Without the full set of candidates even an apparent unique match is unreliable.
        return Map.of();
      }
    }
    paths.values().removeIf(String::isEmpty);
    return paths;
  }

  private static String portable(Path relative) {
    return relative.toString().replace(File.separatorChar, '/');
  }

  /// The JSON form of a report, with the paths from [#capture].
  public static JsonElement describe(Object report, Map<String, String> paths) {
    return Packaged.JSON
        .newBuilder()
        .registerTypeAdapter(CallSite.class, new ProjectSources(paths))
        .create()
        .toJsonTree(report);
  }

  @Override
  public JsonElement serialize(CallSite site, Type type, JsonSerializationContext context) {
    var result = Packaged.JSON.toJsonTree(site).getAsJsonObject();
    var pkg = site.type().substring(0, site.type().lastIndexOf('.') + 1);
    var path = paths.get(pkg.replace('.', '/') + site.file());
    if (path != null) {
      result.addProperty("path", path);
    }
    return result;
  }
}
