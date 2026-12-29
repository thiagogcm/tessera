package dev.nthings.tessera.cli;

import com.google.gson.Gson;
import com.sun.source.util.JavacTask;
import dev.nthings.tessera.cli.Catalog.Signature;
import dev.nthings.tessera.cli.Catalog.Symbol;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.ModuleElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.ExecutableType;
import javax.lang.model.util.ElementFilter;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaFileObject;
import javax.tools.ToolProvider;

/// Runs once at packaging. Resolve inherited generic methods on their public receiver, including
/// methods declared on inaccessible supertypes.
public final class IndexBuilder {
  private final JavacTask javac;
  private final Map<String, TypeElement> types = new TreeMap<>();

  private IndexBuilder(JavacTask javac) {
    this.javac = javac;
    for (var name :
        List.of(
            "dev.nthings.tessera",
            "dev.nthings.tessera.compiler",
            "dev.nthings.tessera.browser",
            "dev.nthings.tessera.markdown")) {
      var module = javac.getElements().getModuleElement(name);
      if (module == null) {
        throw new IllegalStateException("Missing module " + name);
      }
      for (var directive : module.getDirectives()) {
        if (directive instanceof ModuleElement.ExportsDirective export
            && export.getTargetModules() == null) {
          collect(export.getPackage());
        }
      }
    }
    if (types.isEmpty()) {
      throw new IllegalStateException("No exported Tessera types found");
    }
  }

  private void collect(Element owner) {
    for (var type : ElementFilter.typesIn(owner.getEnclosedElements())) {
      if (type.getModifiers().contains(Modifier.PUBLIC)) {
        types.put(type.getQualifiedName().toString(), type);
        collect(type);
      }
    }
  }

  // Show extension hooks declared by public abstract classes, excluding inherited internals.
  private static boolean visible(TypeElement type, Element member) {
    return member.getModifiers().contains(Modifier.PUBLIC)
        || (member.getModifiers().contains(Modifier.PROTECTED)
            && member.getEnclosingElement().equals(type)
            && type.getModifiers().contains(Modifier.ABSTRACT));
  }

  private String signature(DeclaredType owner, Element member) {
    var type = javac.getTypes().asMemberOf(owner, member);
    var name = member.getSimpleName().toString();
    var prefix = member.getModifiers().contains(Modifier.PROTECTED) ? "protected " : "";
    if (member.getModifiers().contains(Modifier.STATIC)) {
      prefix += "static ";
    }
    if (member instanceof ExecutableElement method && type instanceof ExecutableType call) {
      var parameters =
          call.getParameterTypes().stream().map(Object::toString).collect(Collectors.joining(", "));
      if (!call.getTypeVariables().isEmpty()) {
        prefix +=
            call.getTypeVariables().stream()
                .map(v ->
                    v.getUpperBound().toString().equals("java.lang.Object")
                        ? v.toString()
                        : v + " extends " + v.getUpperBound())
                .collect(Collectors.joining(", ", "<", "> "));
      }
      if (method.isVarArgs()) {
        parameters = parameters.replaceFirst("\\[\\]$", "...");
      }
      var exceptions = call.getThrownTypes();
      var suffix =
          exceptions.isEmpty()
              ? ""
              : exceptions.stream()
                  .map(Object::toString)
                  .collect(Collectors.joining(", ", " throws ", ""));
      return prefix + call.getReturnType() + " " + name + "(" + parameters + ")" + suffix;
    }
    return prefix + type + " " + name;
  }

  private List<? extends Element> members(TypeElement type) {
    return javac.getElements().getAllMembers(type).stream()
        .filter(m -> visible(type, m))
        .filter(m -> m.getKind() == ElementKind.METHOD || m.getKind().isField())
        .filter(m -> !m.getEnclosingElement().toString().equals("java.lang.Object"))
        .toList();
  }

  // One compact directory for discovery. Read full overloads only for a matching receiver.
  private void write(Path output) throws IOException {
    var gson = new Gson();
    var directory = new ArrayList<Symbol>();
    var folder = Files.createDirectories(output.resolve("symbols"));
    for (var entry : types.entrySet()) {
      var receiver = entry.getValue();
      var owner = (DeclaredType) receiver.asType();
      var signatures =
          members(receiver).stream()
              .map(m -> new Signature(m.getSimpleName().toString(), signature(owner, m)))
              .distinct()
              .sorted(Comparator.comparing(Signature::declaration))
              .toList();
      var names = signatures.stream().map(Signature::member).distinct().sorted().toList();
      var module = javac.getElements().getModuleOf(receiver).getQualifiedName().toString();
      directory.add(new Symbol(entry.getKey(), module, names));
      Files.writeString(folder.resolve(entry.getKey() + ".json"), gson.toJson(signatures));
    }
    Files.writeString(output.resolve("symbols.json"), gson.toJson(directory));
  }

  public static void main(String... args) throws IOException, InterruptedException {
    var output = Path.of(args[0]);
    var compiler = ToolProvider.getSystemJavaCompiler();
    var modules =
        "dev.nthings.tessera.markdown,dev.nthings.tessera.browser,org.jspecify,com.google.errorprone.annotations";
    var diagnostics = new DiagnosticCollector<JavaFileObject>();
    var options =
        List.of(
            "-proc:none",
            "--module-path",
            System.getProperty("java.class.path"),
            "--limit-modules",
            modules,
            "--add-modules",
            modules);
    try (var files = compiler.getStandardFileManager(null, null, null)) {
      var task = (JavacTask) compiler.getTask(null, files, diagnostics, options, null, List.of());
      new IndexBuilder(task).write(output);
      for (var diagnostic : diagnostics.getDiagnostics()) {
        if (diagnostic.getKind() == Diagnostic.Kind.ERROR) {
          throw new IllegalStateException(diagnostic.toString());
        }
      }
    }
    Reference.writeTools(Path.of(args[2]));
    var build = new Catalog.Build(args[1], revision());
    Files.writeString(output.resolve("build.json"), new Gson().toJson(build));
  }

  private static String revision() throws InterruptedException {
    try {
      var git =
          new ProcessBuilder("git", "rev-parse", "HEAD")
              .redirectError(ProcessBuilder.Redirect.DISCARD)
              .start();
      try (var input = git.getInputStream()) {
        var hash = new String(input.readAllBytes(), StandardCharsets.UTF_8).strip();
        if (git.waitFor() == 0 && hash.matches("[a-f0-9]{40,64}")) {
          return hash;
        }
      }
    } catch (IOException ignored) {
      // A source archive may be built without Git.
    }
    return "main";
  }
}
