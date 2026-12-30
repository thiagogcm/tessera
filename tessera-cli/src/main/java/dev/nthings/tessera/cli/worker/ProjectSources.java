package dev.nthings.tessera.cli.worker;

import com.google.gson.JsonElement;
import com.google.gson.JsonSerializationContext;
import com.google.gson.JsonSerializer;
import dev.nthings.tessera.cli.reply.Packaged;
import dev.nthings.tessera.diagnostic.SourceLocation.CallSite;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import javax.lang.model.SourceVersion;

/// The worker starts in the trusted Maven root. Only report existing, unambiguous source files
/// beneath that root. Neither class loading nor a repository-wide file search is needed.
final class ProjectSources implements JsonSerializer<CallSite> {
  private final Path root = Path.of("").toAbsolutePath();
  private final Set<Path> roots = new HashSet<>();
  private final Map<String, Optional<String>> paths = new HashMap<>();

  private ProjectSources() {
    add(root);
    for (String entry : System.getProperty("java.class.path", "").split(File.pathSeparator)) {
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

  static JsonElement describe(Object report) {
    return Packaged.JSON
        .newBuilder()
        .registerTypeAdapter(CallSite.class, new ProjectSources())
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
      paths
          .computeIfAbsent(relative, this::unique)
          .ifPresent(path -> result.addProperty("path", path));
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
