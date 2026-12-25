package dev.nthings.site.examples;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.DirectiveTree;
import com.sun.source.tree.ExportsTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.ModuleTree;
import com.sun.source.tree.RequiresTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.DocTrees;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TreePath;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.util.List;
import java.util.stream.Stream;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import org.jspecify.annotations.Nullable;

/// What a `module-info.java` says, as the compiler reads it.
record ModuleInfo(CompilationUnitTree unit, ModuleTree module, DocTrees trees) {

  /// Reads `text`, or returns `null` when it does not declare a module.
  static @Nullable ModuleInfo parse(String text) {
    var file = SimpleJavaFileObject.forSource(URI.create("module:///module-info.java"), text);
    var problems = new DiagnosticCollector<JavaFileObject>();
    var task =
        (JavacTask) Compilation.compiler().getTask(null, null, problems, null, null, List.of(file));
    try {
      var unit = task.parse().iterator().next();
      var module = unit.getModule();
      return module == null
              || problems.getDiagnostics().stream()
                  .anyMatch(problem -> problem.getKind() == Diagnostic.Kind.ERROR)
          ? null
          : new ModuleInfo(unit, module, DocTrees.instance(task));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  String name() {
    return module.getName().toString();
  }

  /// The packages that it exports to every module.
  List<String> exports() {
    return directives(ExportsTree.class)
        .filter(exports -> exports.getModuleNames() == null)
        .map(exports -> exports.getPackageName().toString())
        .toList();
  }

  /// The names of the modules that it requires.
  List<? extends ExpressionTree> requires() {
    return directives(RequiresTree.class).map(RequiresTree::getModuleName).toList();
  }

  private <T extends DirectiveTree> Stream<T> directives(Class<T> kind) {
    return module.getDirectives().stream().filter(kind::isInstance).map(kind::cast);
  }

  /// The first sentence of its documentation.
  List<Card.Text> about() {
    return Sentence.of(trees.getDocCommentTree(new TreePath(new TreePath(unit), module)));
  }

  /// The line that names it.
  long line() {
    return unit.getLineMap().getLineNumber(start(module.getName()));
  }

  /// Where `tree` starts in the text.
  int start(Tree tree) {
    return (int) trees.getSourcePositions().getStartPosition(unit, tree);
  }
}
