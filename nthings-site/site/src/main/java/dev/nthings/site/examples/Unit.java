package dev.nthings.site.examples;

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.util.JavacTask;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import org.jspecify.annotations.Nullable;

/// An example as a file that Java can compile. Its imports go to the top, and code that is not a
/// type goes inside one.
final class Unit extends SimpleJavaFileObject {
  private static final Pattern IMPORT = Pattern.compile("(?m)^import\\s+([^;]+?)\\s*;");
  private static final Pattern NAME = Pattern.compile("(?<![\\w.@])[A-Z]\\w*");

  /// The method around statements, whose name no example uses.
  static final String METHOD = "example$";

  /// What an example holds, and what has to surround it.
  private enum Shape {
    TYPES("", ""),
    STATEMENTS("void " + METHOD + "() throws Exception {", "}"),
    MEMBERS("", ""),
    EXPRESSION("Object " + METHOD + "() throws Exception { return ", ";}");

    private final String open;
    private final String close;

    Shape(String open, String close) {
      this.open = open;
      this.close = close;
    }
  }

  /// The characters of the example from `start` to `end`, which are at `at` in the file.
  private record Part(int at, int start, int end) {}

  /// What the examples of one page share: the imports, and the types they declare.
  static final class Page {
    private final String name;
    private final Map<String, String> imports = new LinkedHashMap<>();
    private final Set<String> types = new HashSet<>();
    private int edition = 0;

    /// `name` is the name of a package that no other page has. The examples can use the imports of
    /// `surroundings` without showing them.
    Page(String name, String surroundings) {
      this.name = name;
      IMPORT
          .matcher(surroundings)
          .results()
          .forEach(line -> imports.put(key(line.group(1)), line.group()));
    }

    /// The package of the next example, which declares `types`. Two versions of the same type are
    /// kept apart, and later examples use the last one.
    private String home(List<String> declared) {
      if (declared.stream().anyMatch(types::contains)) {
        types.clear();
        edition++;
      }
      types.addAll(declared);
      return home();
    }

    String home() {
      return edition == 0 ? name : name + edition;
    }
  }

  final Example example;
  final String home;
  private final String text;
  private final List<Part> parts;

  private Unit(Example example, String home, String name, String text, List<Part> parts) {
    super(URI.create("example:///" + home + "/" + name + ".java"), Kind.SOURCE);
    this.example = example;
    this.home = home;
    this.text = text;
    this.parts = parts;
  }

  /// Example number `number`, which can use what `page` has so far. A name that nothing imports is
  /// looked up in `codebase`. Code that is not a type goes inside a subclass of `surroundings`.
  /// Returns `null` for code that is not Java.
  static @Nullable Unit of(
      JavaCompiler compiler,
      Example example,
      int number,
      Page page,
      Codebase codebase,
      String surroundings) {
    var name = "Example" + number;
    var code = example.code();
    var own = new ArrayList<Part>();
    var matcher = IMPORT.matcher(code);
    while (matcher.find()) {
      page.imports.put(key(matcher.group(1)), matcher.group());
      own.add(new Part(0, matcher.start(), matcher.end()));
    }
    // Spaces keep every other character where it is.
    var rest = matcher.replaceAll(match -> " ".repeat(match.group().length()));

    for (var shape : Shape.values()) {
      var types = new ArrayList<String>();
      var open = open(shape, name, surroundings);
      if (!parses(compiler, open + rest + close(shape), shape == Shape.TYPES ? types : null)) {
        continue;
      }
      var home = page.home(types);
      var text = new StringBuilder("package " + home + ";");
      var ownNames = own.stream().map(part -> code.substring(part.start(), part.end())).toList();
      page.imports.forEach((key, line) -> {
        if (!ownNames.contains(line) && !page.types.contains(key)) {
          text.append(line);
        }
      });
      NAME.matcher(rest)
          .results()
          .map(match -> match.group())
          .distinct()
          .filter(type -> !page.imports.containsKey(type) && !page.types.contains(type))
          .map(codebase::only)
          .forEach(type -> text.append(type == null ? "" : "import " + type + ";"));
      var parts = new ArrayList<Part>();
      for (var part : own) {
        parts.add(new Part(text.length(), part.start(), part.end()));
        text.append(code, part.start(), part.end());
      }
      text.append(open);
      parts.add(new Part(text.length(), 0, code.length()));
      text.append(rest).append(close(shape));
      return new Unit(example, home, name, text.toString(), parts);
    }
    return null;
  }

  private static String key(String imported) {
    return imported.endsWith("*") || imported.startsWith("module ")
        ? imported
        : imported.substring(imported.lastIndexOf(".") + 1);
  }

  private static String open(Shape shape, String name, String surroundings) {
    return shape == Shape.TYPES
        ? ""
        : "class " + name + " extends " + surroundings + " {" + shape.open;
  }

  private static String close(Shape shape) {
    return shape == Shape.TYPES ? "" : "\n" + shape.close + "}";
  }

  /// Whether `text` has no syntax errors. With `types`, it must also be nothing but types, whose
  /// names are added there.
  private static boolean parses(JavaCompiler compiler, String text, @Nullable List<String> types) {
    // Java accepts methods outside a class and names the class after the file.
    var implicit = "Implicit$";
    var file =
        new SimpleJavaFileObject(URI.create("example:///" + implicit + ".java"), Kind.SOURCE) {
          @Override
          public CharSequence getCharContent(boolean ignoreEncodingErrors) {
            return text;
          }
        };
    var problems = new DiagnosticCollector<JavaFileObject>();
    var task = (JavacTask) compiler.getTask(null, null, problems, null, null, List.of(file));
    CompilationUnitTree tree;
    try {
      tree = task.parse().iterator().next();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    if (problems.getDiagnostics().stream().anyMatch(p -> p.getKind() == Diagnostic.Kind.ERROR)) {
      return false;
    }
    if (types == null) {
      return true;
    }
    for (var declared : tree.getTypeDecls()) {
      if (declared instanceof ClassTree type) {
        types.add(type.getSimpleName().toString());
      }
    }
    return !types.isEmpty() && !types.contains(implicit);
  }

  /// Where the character at `offset` of the file is in the example, or -1 when it is not from it.
  int inExample(long offset) {
    for (var part : parts) {
      if (offset >= part.at() && offset < part.at() + part.end() - part.start()) {
        return (int) offset - part.at() + part.start();
      }
    }
    return -1;
  }

  /// The line of the documentation that `offset` of the file comes from, or else the first one.
  int line(long offset) {
    var before = example.code().chars().limit(Math.max(0, inExample(offset)));
    return example.line() + (int) before.filter(character -> character == '\n').count();
  }

  @Override
  public CharSequence getCharContent(boolean ignoreEncodingErrors) {
    return text;
  }

  /// A public type of an example is not in a file of its own.
  @Override
  public boolean isNameCompatible(String simpleName, Kind kind) {
    return true;
  }
}
