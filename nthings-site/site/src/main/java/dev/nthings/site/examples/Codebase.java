package dev.nthings.site.examples;

import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import javax.tools.FileObject;
import javax.tools.ForwardingJavaFileManager;
import javax.tools.JavaFileManager;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.StandardLocation;
import org.jspecify.annotations.Nullable;

/// The Java files of a project, as the source path of a compilation. Every module is read as if it
/// had no `module-info.java`, so that one compilation sees them all.
public final class Codebase {
  private static final Pattern PATH = Pattern.compile("(?:.*/)?src/main/java/(.+)\\.java");

  /// One file, by its path in the repository.
  static final class File extends SimpleJavaFileObject {
    final String path;
    final String type;
    private final String text;

    private File(String path, String type, String text) {
      super(URI.create("project:///" + path), Kind.SOURCE);
      this.path = path;
      this.type = type;
      this.text = text;
    }

    @Override
    public CharSequence getCharContent(boolean ignoreEncodingErrors) {
      return text;
    }
  }

  private final Map<String, File> files = new HashMap<>();
  private final Map<String, List<File>> packages = new HashMap<>();
  private final Map<String, List<String>> imports = new HashMap<>();

  /// `files` holds texts by path in the repository. Only files under a `src/main/java` count.
  public Codebase(Map<String, String> files) {
    files.forEach((path, text) -> {
      var match = PATH.matcher(path);
      if (!match.matches() || path.endsWith("-info.java")) {
        return;
      }
      var type = match.group(1).replace("/", ".");
      var file = new File(path, type, text);
      var name = type.substring(type.lastIndexOf(".") + 1);
      this.files.put(type, file);
      packages
          .computeIfAbsent(type.substring(0, type.length() - name.length()), _ -> new ArrayList<>())
          .add(file);
      if (Pattern.compile("(?m)^public [^(=]*\\b" + name + "\\b").matcher(text).find()) {
        imports.computeIfAbsent(name, _ -> new ArrayList<>()).add(type);
      }
    });
  }

  /// The file that declares the top-level type `name`.
  @Nullable File file(String name) {
    return files.get(name);
  }

  /// The qualified name of the only public type called `name`.
  @Nullable String only(String name) {
    var found = imports.getOrDefault(name, List.of());
    return found.size() == 1 ? found.getFirst() : null;
  }

  /// `files` with this code on the source path.
  JavaFileManager over(StandardJavaFileManager files) {
    return new ForwardingJavaFileManager<>(files) {
      @Override
      public boolean hasLocation(Location location) {
        return location == StandardLocation.SOURCE_PATH || super.hasLocation(location);
      }

      @Override
      public Iterable<JavaFileObject> list(
          Location location, String name, Set<JavaFileObject.Kind> kinds, boolean recurse)
          throws java.io.IOException {
        if (location != StandardLocation.SOURCE_PATH) {
          return super.list(location, name, kinds, recurse);
        }
        return kinds.contains(JavaFileObject.Kind.SOURCE)
            ? List.copyOf(packages.getOrDefault(name + ".", List.of()))
            : List.of();
      }

      @Override
      public @Nullable String inferBinaryName(Location location, JavaFileObject file) {
        return file instanceof File own ? own.type : super.inferBinaryName(location, file);
      }

      @Override
      public @Nullable JavaFileObject getJavaFileForInput(
          Location location, String type, JavaFileObject.Kind kind) throws java.io.IOException {
        return location == StandardLocation.SOURCE_PATH
            ? file(type)
            : super.getJavaFileForInput(location, type, kind);
      }

      @Override
      public boolean isSameFile(FileObject a, FileObject b) {
        return a.equals(b) || super.isSameFile(a, b);
      }
    };
  }
}
