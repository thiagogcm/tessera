package dev.nthings.site.examples;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.MemberReferenceTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.StatementTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.SourcePositions;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import com.sun.source.util.TreeScanner;
import com.sun.source.util.Trees;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.TypeMirror;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.StandardLocation;
import javax.tools.ToolProvider;
import org.jspecify.annotations.Nullable;

/// The Java examples of one documentation, compiled against the code they are about. The code comes
/// from the commit that is documented, and only what it depends on from the class path.
///
/// An example can be a file, statements, members of a class, one expression or directives of a
/// module. It can use the imports and types of the examples before it on the page, and any public
/// type of the project. Other names it takes for granted are declared in the [Surroundings]. In a
/// list of mistakes, Java has to reject every statement.
public final class Examples {
  /// A project without examples to compile.
  public static final Examples NONE = new Examples(Map.of());

  /// Java that declares what examples use without declaring it, as members of a class
  /// `Surroundings`, which can extend a class from the tests of the project, and as imports. A page
  /// that means something else by a name has a class of its own, which is called `SdkIntegration`
  /// for `sdk-integration.md`.
  public record Surroundings(Path file, String text) {
    private static final String NAME = "Surroundings";

    private String type(String page) {
      var name =
          Arrays.stream(page.split("\\W+"))
              .map(word -> word.substring(0, 1).toUpperCase(Locale.ROOT) + word.substring(1))
              .collect(Collectors.joining());
      return Pattern.compile("\\bclass " + name + "\\b").matcher(text).find() ? name : NAME;
    }
  }

  private record Place(String page, int line) {}

  private final Map<Place, List<Mark>> marks;

  /// The pages that use a declaration, by its address.
  private final Map<String, Set<String>> uses = new HashMap<>();

  private Examples(Map<Place, List<Mark>> marks) {
    this.marks = marks;
    marks.forEach((place, names) -> {
      for (var name : names) {
        var declaration = name.card().reference();
        if (declaration != null) {
          uses.computeIfAbsent(declaration.url(), _ -> new HashSet<>()).add(place.page());
        }
      }
    });
  }

  /// The pages with an example that uses what is declared at the address `declaration`.
  public Set<String> pages(String declaration) {
    return uses.getOrDefault(declaration, Set.of());
  }

  /// The names in the example that starts on `line` of `page`, or `null` when that code is not a
  /// compiled example.
  public @Nullable List<Mark> marks(String page, int line) {
    return marks.get(new Place(page, line));
  }

  /// Compiles `examples`, which are in the order of their pages. `docs` names the documentation in
  /// messages. `guides` holds the page that explains a type, by its name, and `files` is the public
  /// address of the files of `codebase`.
  ///
  /// Throws an [IllegalStateException] that lists every error with its file and line.
  public static Examples compile(
      String docs,
      List<Example> examples,
      Codebase codebase,
      Surroundings surroundings,
      Map<String, String> guides,
      String files) {
    if (examples.isEmpty()) {
      return NONE;
    }
    var compiler =
        Objects.requireNonNull(
            ToolProvider.getSystemJavaCompiler(), "Compiling the examples needs a JDK");
    var errors = new TreeSet<String>();
    var marks = new HashMap<Place, List<Mark>>();
    var units = new ArrayList<Unit>();
    var directives = new Directives(compiler, codebase, files);
    var pages = new HashMap<String, Unit.Page>();
    for (var example : examples) {
      var modules =
          directives.marks(
              example,
              (line, error) ->
                  errors.add("%s/%s.md:%d: %s".formatted(docs, example.page(), line, error)));
      if (modules != null) {
        marks.put(new Place(example.page(), example.line()), modules);
        continue;
      }
      var name = "in_" + example.page().replaceAll("\\W", "_");
      var page =
          pages.computeIfAbsent(example.page(), _ -> new Unit.Page(name, surroundings.text()));
      var type = surroundings.type(example.page());
      var unit = Unit.of(compiler, example, units.size() + 1, page, codebase, type);
      if (unit == null) {
        errors.add("%s/%s.md:%d: not Java".formatted(docs, example.page(), example.line()));
      } else {
        units.add(unit);
      }
    }
    if (units.isEmpty()) {
      report(errors);
      return new Examples(marks);
    }
    var homes = units.stream().map(unit -> unit.home).collect(Collectors.toSet());
    var sources = new ArrayList<JavaFileObject>(units);
    homes.forEach(home -> sources.add(new Around(home, surroundings.text())));

    var problems = new DiagnosticCollector<JavaFileObject>();
    try (var standard = compiler.getStandardFileManager(problems, null, StandardCharsets.UTF_8);
        var jdk = new JdkSources(compiler)) {
      standard.setLocationFromPaths(StandardLocation.CLASS_PATH, classPath());
      var options = List.of("-proc:none", "-implicit:none", "-Xprefer:source", "-Xmaxerrs", "9999");
      var task =
          (JavacTask)
              compiler.getTask(null, codebase.over(standard), problems, options, null, sources);
      var trees = new ArrayList<CompilationUnitTree>();
      task.parse().forEach(trees::add);
      task.analyze();
      var mistakes = new HashMap<Unit, List<Diagnostic<? extends JavaFileObject>>>();
      for (var problem : problems.getDiagnostics()) {
        // The project has a build of its own, which knows more than this class path.
        if (problem.getKind() != Diagnostic.Kind.ERROR
            || problem.getSource() instanceof Codebase.File) {
          continue;
        }
        // A name that does not exist is a mistake that nobody meant to show.
        if (problem.getSource() instanceof Unit unit
            && !unit.example.compiles()
            && !problem.getCode().startsWith("compiler.err.cant.resolve")) {
          mistakes.computeIfAbsent(unit, _ -> new ArrayList<>()).add(problem);
        } else {
          errors.add(message(docs, problem, surroundings));
        }
      }
      for (var i = 0; i < units.size(); i++) {
        var unit = units.get(i);
        if (!unit.example.compiles()) {
          accepted(unit, trees.get(i), Trees.instance(task), mistakes.getOrDefault(unit, List.of()))
              .forEach(line ->
                  errors.add(
                      "%s/%s.md:%d: this compiles, but is shown as a mistake"
                          .formatted(docs, unit.example.page(), line)));
        }
      }
      report(errors);
      var describer = new Describer(task, codebase, jdk, guides, files, homes);
      for (var i = 0; i < units.size(); i++) {
        var unit = units.get(i);
        var names = new Names(unit, trees.get(i), Trees.instance(task), describer);
        names.scan(new TreePath(trees.get(i)), null);
        mistakes.getOrDefault(unit, List.of()).forEach(names::mistake);
        marks.put(
            new Place(unit.example.page(), unit.example.line()), List.copyOf(names.found.values()));
      }
      return new Examples(marks);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static void report(Set<String> errors) {
    if (!errors.isEmpty()) {
      throw new IllegalStateException(
          "These examples do not compile:\n" + String.join("\n", errors));
    }
  }

  /// The lines of the statements in a list of mistakes for which there is no problem.
  private static List<Integer> accepted(
      Unit unit,
      CompilationUnitTree root,
      Trees trees,
      List<Diagnostic<? extends JavaFileObject>> problems) {
    var positions = trees.getSourcePositions();
    var lines = new ArrayList<Integer>();
    new TreeScanner<@Nullable Void, @Nullable Void>() {
      @Override
      public @Nullable Void visitMethod(MethodTree method, @Nullable Void nothing) {
        // The compiler adds a constructor, which has a statement too.
        var statements =
            method.getName().contentEquals(Unit.METHOD)
                ? method.getBody().getStatements()
                : List.<StatementTree>of();
        for (var statement : statements) {
          var start = positions.getStartPosition(root, statement);
          var end = positions.getEndPosition(root, statement);
          if (problems.stream()
              .noneMatch(at -> at.getPosition() >= start && at.getPosition() < end)) {
            lines.add(unit.line(start));
          }
        }
        return null;
      }
    }.scan(root, null);
    return lines;
  }

  private static final class Around extends SimpleJavaFileObject {
    private final String text;

    Around(String home, String text) {
      super(URI.create("around:///" + home + "/Surroundings.java"), Kind.SOURCE);
      this.text = "package " + home + "; " + text;
    }

    @Override
    public CharSequence getCharContent(boolean ignoreEncodingErrors) {
      return text;
    }
  }

  private static String message(
      String docs, Diagnostic<? extends JavaFileObject> problem, Surroundings surroundings) {
    var text =
        problem
            .getMessage(Locale.ENGLISH)
            .lines()
            .map(String::strip)
            .filter(line -> !line.startsWith("location:"))
            .collect(Collectors.joining(", "))
            .replaceAll("\\s+", " ");
    return switch (problem.getSource()) {
      case Unit unit ->
          "%s/%s.md:%d: %s"
              .formatted(docs, unit.example.page(), unit.line(problem.getPosition()), text);
      case Around _ -> "%s:%d: %s".formatted(surroundings.file(), problem.getLineNumber(), text);
      case null, default -> text;
    };
  }

  /// What this program runs with, which Maven keeps in a class loader of its own.
  static List<Path> classPath() {
    if (Examples.class.getClassLoader() instanceof URLClassLoader loader) {
      return Arrays.stream(loader.getURLs())
          .map(url -> Path.of(URI.create(url.toString())))
          .toList();
    }
    return Arrays.stream(System.getProperty("java.class.path").split(File.pathSeparator))
        .map(Path::of)
        .toList();
  }

  /// Finds the names of one example.
  private static final class Names extends TreePathScanner<@Nullable Void, @Nullable Void> {
    private final TreeMap<Integer, Mark> found = new TreeMap<>();
    private final Unit unit;
    private final CharSequence text;
    private final CompilationUnitTree root;
    private final Trees trees;
    private final SourcePositions positions;
    private final Describer describer;

    Names(Unit unit, CompilationUnitTree root, Trees trees, Describer describer) {
      this.unit = unit;
      this.text = unit.getCharContent(true);
      this.root = root;
      this.trees = trees;
      this.positions = trees.getSourcePositions();
      this.describer = describer;
    }

    @Override
    public @Nullable Void visitIdentifier(IdentifierTree tree, @Nullable Void nothing) {
      add(positions.getStartPosition(root, tree), tree.getName(), null);
      return super.visitIdentifier(tree, nothing);
    }

    @Override
    public @Nullable Void visitMemberSelect(MemberSelectTree tree, @Nullable Void nothing) {
      member(tree, tree.getIdentifier(), tree.getExpression());
      return super.visitMemberSelect(tree, nothing);
    }

    @Override
    public @Nullable Void visitMemberReference(MemberReferenceTree tree, @Nullable Void nothing) {
      member(tree, tree.getName(), tree.getQualifierExpression());
      return super.visitMemberReference(tree, nothing);
    }

    private void member(Tree tree, CharSequence name, Tree of) {
      add(
          positions.getEndPosition(root, tree) - name.length(),
          name,
          trees.getTypeMirror(new TreePath(getCurrentPath(), of)));
    }

    @Override
    public @Nullable Void visitVariable(VariableTree tree, @Nullable Void nothing) {
      var type = tree.getType() == null ? -1 : positions.getEndPosition(root, tree.getType());
      var from = Math.max(type, positions.getStartPosition(root, tree));
      add(find(tree.getName() + "\\b", from), tree.getName(), null);
      return super.visitVariable(tree, nothing);
    }

    /// A method that an example declares is described by the one it implements.
    @Override
    public @Nullable Void visitMethod(MethodTree tree, @Nullable Void nothing) {
      if (trees.getElement(getCurrentPath()) instanceof ExecutableElement method) {
        var implemented = describer.implemented(method, (TypeElement) method.getEnclosingElement());
        var card = implemented == null ? null : describer.describe(implemented, null);
        if (card != null) {
          var from = positions.getStartPosition(root, tree);
          mark(find(tree.getName() + "\\s*\\(", from), tree.getName(), card);
        }
      }
      return super.visitMethod(tree, nothing);
    }

    /// Marks the name that `problem` is about, in place of what the name stands for.
    void mistake(Diagnostic<? extends JavaFileObject> problem) {
      var at = (int) problem.getPosition();
      // A call is found at its parenthesis or at the dot before its name.
      var start = text.charAt(at) == '.' ? at + 1 : at;
      while (text.charAt(at) == '(' && Character.isJavaIdentifierPart(text.charAt(start - 1))) {
        start--;
      }
      var end = start;
      while (Character.isJavaIdentifierPart(text.charAt(end))) {
        end++;
      }
      if (end == start) {
        // Not a name, such as a text. A mark stays on one line.
        end = (int) problem.getEndPosition();
        var line = text.toString().indexOf('\n', start);
        end = line < 0 ? end : Math.min(end, line);
      }
      var from = unit.inExample(start);
      var to = from + end - start;
      if (from >= 0 && to > from) {
        var message =
            problem.getMessage(Locale.ENGLISH).replaceAll("\\b(?:[a-z]\\w*\\.)+(?=[A-Z])", "");
        found.subMap(from, to).clear();
        found.put(from, new Mark(from, to, Card.mistake(message)));
      }
    }

    private long find(String pattern, long from) {
      var matcher = Pattern.compile("\\b" + pattern).matcher(text);
      return from >= 0 && matcher.find((int) from) ? matcher.start() : -1;
    }

    private void add(long at, CharSequence name, @Nullable TypeMirror receiver) {
      var element = trees.getElement(getCurrentPath());
      if (element != null && !Set.of("this", "super", "class").contains(name.toString())) {
        var card = describer.describe(element, receiver);
        if (card != null) {
          mark(at, name, card);
        }
      }
    }

    /// The compiler adds names that nobody wrote, which are not in the text.
    private void mark(long at, CharSequence name, Card card) {
      var start = at < 0 ? -1 : unit.inExample(at);
      var end = start + name.length();
      if (start >= 0
          && end <= unit.example.code().length()
          && name.length() > 0
          && unit.example.code().substring(start, end).contentEquals(name)) {
        found.putIfAbsent(start, new Mark(start, end, card));
      }
    }
  }
}
