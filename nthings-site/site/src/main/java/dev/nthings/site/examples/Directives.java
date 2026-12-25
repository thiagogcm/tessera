package dev.nthings.site.examples;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ModuleTree;
import com.sun.source.tree.RequiresTree;
import com.sun.source.util.DocTrees;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TreePath;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.module.ModuleFinder;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import org.jspecify.annotations.Nullable;

/// Reads an example that is a part of a `module-info.java`, such as `requires org.example;`. The
/// project is compiled without its modules, so this looks the names up in their files.
final class Directives {
  private static final String OPEN = "module example {";

  private final JavaCompiler compiler;
  private final Codebase codebase;
  private final String files;

  /// `files` is the address of the files of `codebase`.
  Directives(JavaCompiler compiler, Codebase codebase, String files) {
    this.compiler = compiler;
    this.codebase = codebase;
    this.files = files;
  }

  /// The modules of the project that `example` requires, or `null` when it holds anything but
  /// directives. A module that neither the project nor Java has goes to `errors`, with its line in
  /// the documentation.
  @Nullable List<Mark> marks(Example example, BiConsumer<Integer, String> errors) {
    var parsed = parse(OPEN + example.code() + "\n}");
    if (parsed == null) {
      return null;
    }
    var marks = new ArrayList<Mark>();
    for (var directive : parsed.module().getDirectives()) {
      if (!(directive instanceof RequiresTree requires)) {
        continue;
      }
      var tree = requires.getModuleName();
      var name = tree.toString();
      var start = (int) parsed.start(tree) - OPEN.length();
      if (codebase.module(name) != null) {
        marks.add(new Mark(start, start + name.length(), card(name)));
      } else if (ModuleFinder.ofSystem().find(name).isEmpty()) {
        var before = example.code().substring(0, start).chars().filter(c -> c == '\n').count();
        errors.accept(example.line() + (int) before, "module not found: " + name);
      }
    }
    return List.copyOf(marks);
  }

  private Card card(String name) {
    var file = Objects.requireNonNull(codebase.module(name));
    var parsed = Objects.requireNonNull(parse(file.getCharContent(true).toString()));
    var path = new TreePath(new TreePath(parsed.unit()), parsed.module());
    var line = parsed.unit().getLineMap().getLineNumber(parsed.start(parsed.module().getName()));
    return new Card(
        "module",
        "",
        "module " + name,
        Sentence.of(parsed.trees().getDocCommentTree(path)),
        null,
        new Card.Reference(files + file.path + "#L" + line, "module-info.java, line " + line));
  }

  private record Parsed(CompilationUnitTree unit, ModuleTree module, DocTrees trees) {
    long start(com.sun.source.tree.Tree tree) {
      return trees.getSourcePositions().getStartPosition(unit, tree);
    }
  }

  private @Nullable Parsed parse(String text) {
    var file =
        new SimpleJavaFileObject(
            URI.create("example:///module-info.java"), JavaFileObject.Kind.SOURCE) {
          @Override
          public CharSequence getCharContent(boolean ignoreEncodingErrors) {
            return text;
          }
        };
    var problems = new DiagnosticCollector<JavaFileObject>();
    var task = (JavacTask) compiler.getTask(null, null, problems, null, null, List.of(file));
    try {
      var unit = task.parse().iterator().next();
      var module = unit.getModule();
      return module == null
              || problems.getDiagnostics().stream()
                  .anyMatch(problem -> problem.getKind() == Diagnostic.Kind.ERROR)
          ? null
          : new Parsed(unit, module, DocTrees.instance(task));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
