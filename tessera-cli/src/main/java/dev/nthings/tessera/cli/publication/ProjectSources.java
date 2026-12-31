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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import javax.lang.model.SourceVersion;
import org.jspecify.annotations.Nullable;

/// The worker starts in the trusted project root. Only report existing, unambiguous source files
/// beneath that root. Neither class loading nor a repository-wide file search is needed.
public final class ProjectSources implements JsonSerializer<CallSite> {
  private final Path root = Path.of("").toAbsolutePath();
  private final Set<Path> roots = new HashSet<>();
  private final Map<String, Optional<String>> paths = new HashMap<>();

  private final Function<String, Optional<String>> lookup;

  private ProjectSources(Map<String, String> captured) {
    lookup = name -> Optional.ofNullable(captured.get(name));
  }

  private ProjectSources() {
    this(List.of(System.getProperty("java.class.path", "").split(File.pathSeparator)));
  }

  private ProjectSources(List<String> entries) {
    lookup = this::unique;
    add(root);
    for (String entry : entries) {
      var directory = Path.of(entry).toAbsolutePath().normalize().getParent();
      if (directory == null || !directory.endsWith("target")) {
        continue;
      }
      var module = directory.getParent();
      if (module != null) {
        add(module);
      }
    }
    try (var children = Files.list(root)) {
      children.filter(dir -> Files.isRegularFile(dir.resolve("pom.xml"))).forEach(this::add);
    } catch (IOException unavailable) {
      // A read-only worker may have access only to the supplied class path.
    }
  }

  private void add(Path module) {
    var source = module.resolve("src/main/java");
    if (source.startsWith(root) && Files.isDirectory(source)) {
      roots.add(source);
    }
  }

  // Resolve paths against the project as it existed when the publication was prepared.
  static Map<String, String> capture(List<String> entries) {
    var paths = new TreeMap<String, String>();
    var sources = new ProjectSources(entries);
    for (var dir : sources.roots) {
      try (var files = Files.walk(dir)) {
        files
            .filter(p -> p.toString().endsWith(".java") && Files.isRegularFile(p))
            .forEach(file -> {
              var relative = dir.relativize(file).toString().replace(File.separatorChar, '/');
              var path = sources.root.relativize(file).toString().replace(File.separatorChar, '/');
              paths.merge(relative, path, (a, b) -> "");
            });
      } catch (IOException | UncheckedIOException failure) {
        // Without the full set of candidates even an apparent unique match is unreliable.
        return Map.of();
      }
    }
    paths.values().removeIf(String::isEmpty);
    return paths;
  }

  public static JsonElement describe(Object report, @Nullable Map<String, String> captured) {
    return Packaged.JSON
        .newBuilder()
        .registerTypeAdapter(
            CallSite.class, captured == null ? new ProjectSources() : new ProjectSources(captured))
        .create()
        .toJsonTree(report);
  }

  @Override
  public JsonElement serialize(CallSite site, Type type, JsonSerializationContext context) {
    var result = Packaged.JSON.toJsonTree(site).getAsJsonObject();
    String pkg = site.type().substring(0, Math.max(0, site.type().lastIndexOf('.')));
    if ((pkg.isEmpty() || SourceVersion.isName(pkg))
        && site.file().endsWith(".java")
        && SourceVersion.isIdentifier(site.file().substring(0, site.file().length() - 5))) {
      String relative = (pkg.isEmpty() ? "" : pkg.replace('.', '/') + "/") + site.file();
      paths.computeIfAbsent(relative, lookup).ifPresent(path -> result.addProperty("path", path));
    }
    return result;
  }

  private Optional<String> unique(String relative) {
    var candidates =
        roots.stream()
            .map(dir -> dir.resolve(relative))
            .filter(Files::isRegularFile)
            .limit(2)
            .toList();
    return candidates.size() == 1
        ? Optional.of(
            root.relativize(candidates.getFirst()).toString().replace(File.separatorChar, '/'))
        : Optional.empty();
  }
}
