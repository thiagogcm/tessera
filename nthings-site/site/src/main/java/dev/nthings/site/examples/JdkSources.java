package dev.nthings.site.examples;

import com.sun.source.doctree.DocCommentTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.DocTrees;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TreePath;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.zip.ZipFile;
import javax.lang.model.element.Element;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import javax.tools.JavaCompiler;
import javax.tools.SimpleJavaFileObject;
import org.jspecify.annotations.Nullable;

/// The documentation in the sources that come with a JDK. A JDK without them has none.
final class JdkSources implements AutoCloseable {
  /// What the source says about an element that a class file does not.
  record Found(@Nullable DocCommentTree comment, List<String> parameters) {}

  private record File(DocTrees trees, TreePath unit) {}

  private static final Found NOTHING = new Found(null, List.of());

  private final JavaCompiler compiler;
  private final @Nullable ZipFile sources;
  private final Map<String, @Nullable File> files = new HashMap<>();

  JdkSources(JavaCompiler compiler) {
    this.compiler = compiler;
    var file = Path.of(System.getProperty("java.home"), "lib", "src.zip");
    try {
      sources = Files.exists(file) ? new ZipFile(file.toFile()) : null;
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /// Finds `element`, which `module` declares.
  Found find(String module, Element element) {
    if (!(element instanceof TypeElement type)) {
      var owner = element.getEnclosingElement();
      var path = owner instanceof TypeElement type ? path(module, type) : null;
      return path == null ? NOTHING : member(module, path, (TypeElement) owner, element);
    }
    var path = path(module, type);
    return path == null ? NOTHING : new Found(comment(module, type, path), List.of());
  }

  private Found member(String module, TreePath path, TypeElement owner, Element element) {
    for (var member : ((ClassTree) path.getLeaf()).getMembers()) {
      switch (member) {
        case MethodTree method
            when element instanceof ExecutableElement executable
                && method.getName().contentEquals(element.getSimpleName())
                && parameters(method).equals(Signatures.erasedParameters(executable, false)) -> {
          return new Found(
              comment(module, owner, new TreePath(path, method)),
              method.getParameters().stream()
                  .map(parameter -> parameter.getName().toString())
                  .toList());
        }
        case VariableTree field
            when element.getKind().isField()
                && field.getName().contentEquals(element.getSimpleName()) -> {
          return new Found(comment(module, owner, new TreePath(path, field)), List.of());
        }
        default -> {}
      }
    }
    return NOTHING;
  }

  /// The simple types of the parameters of `method`, without type arguments and annotations.
  private static String parameters(MethodTree method) {
    return method.getParameters().stream()
        .map(parameter ->
            parameter
                .getType()
                .toString()
                .replaceAll("@\\w+(\\([^)]*\\))?\\s*", "")
                .replaceAll("<.*>", "")
                .replaceAll("[\\w.]+\\.(?=\\w)", "")
                .replace("...", "[]"))
        .collect(Collectors.joining(","));
  }

  private @Nullable DocCommentTree comment(String module, TypeElement type, TreePath path) {
    var file = file(module, top(type));
    return file == null ? null : file.trees().getDocCommentTree(path);
  }

  private @Nullable TreePath path(String module, TypeElement type) {
    if (!(type.getEnclosingElement() instanceof TypeElement outer)) {
      var file = file(module, type);
      return file == null ? null : declared(file.unit(), type);
    }
    var path = path(module, outer);
    return path == null ? null : declared(path, type);
  }

  private static @Nullable TreePath declared(TreePath in, TypeElement type) {
    List<? extends Tree> members =
        in.getLeaf() instanceof ClassTree outer
            ? outer.getMembers()
            : in.getCompilationUnit().getTypeDecls();
    for (var member : members) {
      if (member instanceof ClassTree found
          && found.getSimpleName().contentEquals(type.getSimpleName())) {
        return new TreePath(in, found);
      }
    }
    return null;
  }

  private static TypeElement top(TypeElement type) {
    var top = type;
    while (top.getEnclosingElement() instanceof TypeElement outer) {
      top = outer;
    }
    return top;
  }

  private @Nullable File file(String module, TypeElement type) {
    var name = module + "/" + type.getQualifiedName().toString().replace(".", "/") + ".java";
    if (!files.containsKey(name)) {
      files.put(name, read(name));
    }
    return files.get(name);
  }

  private @Nullable File read(String name) {
    var entry = sources == null ? null : sources.getEntry(name);
    if (entry == null) {
      return null;
    }
    try (var stream = sources.getInputStream(entry)) {
      var text = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
      var file =
          new SimpleJavaFileObject(URI.create("jdk:///" + name), SimpleJavaFileObject.Kind.SOURCE) {
            @Override
            public CharSequence getCharContent(boolean ignoreEncodingErrors) {
              return text;
            }
          };
      var task = (JavacTask) compiler.getTask(null, null, _ -> {}, null, null, List.of(file));
      var unit = task.parse().iterator().next();
      return new File(DocTrees.instance(task), new TreePath(unit));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  @Override
  public void close() throws IOException {
    if (sources != null) {
      sources.close();
    }
  }
}
