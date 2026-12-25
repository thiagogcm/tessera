package dev.nthings.site.examples;

import java.net.URI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import javax.tools.FileObject;
import javax.tools.ForwardingJavaFileManager;
import javax.tools.JavaFileManager;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.StandardLocation;
import org.jspecify.annotations.Nullable;

/// The Java files of a project and of its tests, as the source path of a compilation. Every module
/// is read as if it had no `module-info.java`, so that one compilation sees them all.
public final class Codebase {
  private static final Pattern PATH = Pattern.compile("(?:.*/)?src/(main|test)/java/(.+)\\.java");
  private static final Pattern NESTED = Pattern.compile("\\b([A-Z]\\w*)\\.");
  private static final Pattern MODULE = Pattern.compile("(?m)^\\s*(?:open )?module ([\\w.]+)");

  /// An export to every module.
  private static final Pattern EXPORT = Pattern.compile("(?m)^\\s*exports\\s+([\\w.]+)\\s*;");

  /// One file, by its path in the repository.
  static final class File extends SimpleJavaFileObject {
    final String path;
    final String type;

    /// Whether this is a part of the tests.
    final boolean isTest;

    private final String text;

    private File(String path, String type, boolean isTest, String text) {
      super(URI.create("project:///" + path), Kind.SOURCE);
      this.path = path;
      this.type = type;
      this.isTest = isTest;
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
  private final Map<String, File> modules = new TreeMap<>();
  private final Map<String, File> descriptions = new HashMap<>();
  private final Set<String> tests = new HashSet<>();

  /// `files` holds texts by path in the repository. Only files under a `src/main/java` or a
  /// `src/test/java` count.
  public Codebase(Map<String, String> files) {
    files.forEach((path, text) -> {
      var match = PATH.matcher(path);
      if (!match.matches()) {
        return;
      }
      var isTest = match.group(1).equals("test");
      var type = match.group(2).replace("/", ".");
      if (type.endsWith(".package-info")) {
        if (!isTest) {
          var described = type.substring(0, type.lastIndexOf("."));
          descriptions.put(described, new File(path, type, false, text));
        }
        return;
      }
      if (type.equals("module-info")) {
        var module = MODULE.matcher(text);
        if (module.find()) {
          modules.put(module.group(1), new File(path, module.group(1), isTest, text));
        }
        return;
      }
      var file = new File(path, type, isTest, text);
      var name = type.substring(type.lastIndexOf(".") + 1);
      this.files.put(type, file);
      if (isTest) {
        tests.add(name);
      }
      packages
          .computeIfAbsent(type.substring(0, type.length() - name.length()), _ -> new ArrayList<>())
          .add(file);
      if (!isTest && Pattern.compile("(?m)^public [^(=]*\\b" + name + "\\b").matcher(text).find()) {
        imports.computeIfAbsent(name, _ -> new ArrayList<>()).add(type);
      }
    });
  }

  /// The file that declares the top-level type `name`.
  @Nullable File file(String name) {
    return files.get(name);
  }

  /// The file that declares the module `name`.
  @Nullable File module(String name) {
    return modules.get(name);
  }

  /// The packages that the modules of the project export to everyone, with the name of the module
  /// of each.
  Map<String, String> exports() {
    var exports = new LinkedHashMap<String, String>();
    modules.forEach((module, file) -> {
      if (!file.isTest) {
        EXPORT.matcher(file.text).results().forEach(line -> exports.put(line.group(1), module));
      }
    });
    return exports;
  }

  /// The files of the package `name`, apart from tests, with the one that describes it.
  List<File> filesOf(String name) {
    var files =
        packages.getOrDefault(name + ".", List.of()).stream()
            .filter(file -> !file.isTest)
            .sorted(Comparator.comparing(file -> file.type));
    return Stream.concat(Stream.ofNullable(descriptions.get(name)), files).toList();
  }

  /// The qualified name of the only public type called `name`, apart from tests.
  @Nullable String only(String name) {
    var found = imports.getOrDefault(name, List.of());
    return found.size() == 1 ? found.getFirst() : null;
  }

  /// `signature` with the types that a class of the tests declares inside it by their own names. An
  /// example takes such a type for granted, and its reader has never heard of the class.
  String withoutTests(String signature) {
    return NESTED
        .matcher(signature)
        .replaceAll(match -> tests.contains(match.group(1)) ? "" : match.group());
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
