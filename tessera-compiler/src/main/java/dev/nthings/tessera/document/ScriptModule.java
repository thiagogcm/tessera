package dev.nthings.tessera.document;

import dev.nthings.tessera.compiler.Asset;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/// A third-party ES module, such as a chart or date library, that a [PageScript] imports by
/// [#name]. Declare it with [PageScript#withImports(ScriptModule...)]. The compiler publishes the
/// files in a content-hashed directory under `<assetBase>/modules/` on the site's own origin, and
/// each page that runs an importing script gets a `<script type="importmap">` that maps the name to
/// that file, so the script can write `import { format } from "date-fns";`.
///
/// A vendored module that imports another vendored module by name works when the page script
/// declares both. Two different modules with one name in one compilation are reported as
/// `script-module-conflict`.
///
/// - `name`: the bare import specifier, such as `chart` or `@scope/lib`: letters, digits, `.`, `_`,
///   `-` and `/`, not starting with `.` or `/`, with an optional leading `@scope/`
/// - `entry`: the entry asset's path within the module, such as `/index.js`
/// - `files`: the entry and its dependencies, rooted at the module's own directory
public final class ScriptModule {
  private final String name;
  private final String entry;
  private final List<Asset> files;
  // Content hashing walks every byte of every file; PageScript keys hash this once per page.
  private final int hash;

  private static final Pattern SAFE_PATH = Pattern.compile("(/[a-zA-Z0-9_@~-][a-zA-Z0-9_.@~-]*)+");

  private static final Pattern NAME =
      Pattern.compile(
          "(?:@[A-Za-z0-9_-][A-Za-z0-9._-]*/)?[A-Za-z0-9_-][A-Za-z0-9._-]*(?:/[A-Za-z0-9._-]+)*");

  /// Throws IllegalArgumentException unless `name` is a bare import specifier.
  private ScriptModule(String name, String entry, List<Asset> files) {
    if (!NAME.matcher(name).matches() || name.contains("..")) {
      throw new IllegalArgumentException("Script module name must be a bare specifier: " + name);
    }
    files = files.stream().sorted(Comparator.comparing(Asset::path)).toList();
    var paths = new HashSet<String>();
    for (var file : files) {
      if (!SAFE_PATH.matcher(file.path()).matches() || !paths.add(file.path())) {
        throw new IllegalArgumentException("Invalid or duplicate module path: " + file.path());
      }
    }
    if (!paths.contains(entry) || !(entry.endsWith(".js") || entry.endsWith(".mjs"))) {
      throw new IllegalArgumentException("Missing JavaScript entry: " + entry);
    }
    for (var path : paths) {
      for (int slash = path.indexOf('/', 1); slash >= 0; slash = path.indexOf('/', slash + 1)) {
        if (paths.contains(path.substring(0, slash))) {
          throw new IllegalArgumentException("Module file also used as a directory: " + path);
        }
      }
    }
    this.name = Objects.requireNonNull(name);
    this.entry = Objects.requireNonNull(entry);
    this.files = Objects.requireNonNull(files);
    this.hash = Objects.hash(name, entry, files);
  }

  /// Snapshots a browser build, preserving relative imports and binary resources. Pass the entry
  /// relative to the build directory. Symbolic links are skipped.
  public static ScriptModule directory(String name, Path directory, String entry) {
    try (var paths = Files.walk(directory)) {
      var files =
          paths
              .filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
              .map(path ->
                  Asset.file("/" + directory.relativize(path).toString().replace('\\', '/'), path))
              .toList();
      return new ScriptModule(name, "/" + entry, files);
    } catch (IOException error) {
      throw new UncheckedIOException("Cannot read module directory " + directory, error);
    }
  }

  /// The module `name` with `source`.
  public static ScriptModule of(String name, String source) {
    return new ScriptModule(name, "/index.js", List.of(Asset.text("/index.js", source)));
  }

  /// A generated module with an absolute entry path relative to the module root.
  public static ScriptModule of(String name, String entry, List<Asset> files) {
    return new ScriptModule(name, entry, files);
  }

  /// Reads `source` as UTF-8 now. Throws UncheckedIOException if the file cannot be read.
  public static ScriptModule file(String name, Path source) {
    try {
      return of(name, Files.readString(source, StandardCharsets.UTF_8));
    } catch (IOException e) {
      throw new UncheckedIOException("Cannot read script module " + source, e);
    }
  }

  /// Loads the module source bundled as `resource`, resolved relative to the package of `anchor`.
  /// Throws IllegalArgumentException if the resource is missing.
  public static ScriptModule fromResource(String name, Class<?> anchor, String resource) {
    return of(name, PageScript.readResource(anchor, resource));
  }

  public String name() {
    return name;
  }

  public String entry() {
    return entry;
  }

  public List<Asset> files() {
    return files;
  }

  @Override
  public boolean equals(@Nullable Object other) {
    return this == other
        || (other instanceof ScriptModule that
            && hash == that.hash
            && Objects.equals(name, that.name)
            && Objects.equals(entry, that.entry)
            && Objects.equals(files, that.files));
  }

  @Override
  public int hashCode() {
    return hash;
  }
}
