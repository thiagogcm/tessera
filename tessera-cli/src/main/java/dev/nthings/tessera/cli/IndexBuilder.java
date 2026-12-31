package dev.nthings.tessera.cli;

import com.google.gson.Gson;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.ImportTree;
import com.sun.source.tree.MemberReferenceTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.NewClassTree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TreePathScanner;
import com.sun.source.util.Trees;
import dev.nthings.tessera.cli.Catalog.Signature;
import dev.nthings.tessera.cli.Catalog.Symbol;
import dev.nthings.tessera.cli.protocol.Packaged;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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

  private static String memberName(Element member) {
    return (member.getKind() == ElementKind.CONSTRUCTOR ? member.getEnclosingElement() : member)
        .getSimpleName()
        .toString();
  }

  private String signature(DeclaredType owner, Element member) {
    var type = javac.getTypes().asMemberOf(owner, member);
    var name = memberName(member);
    var prefix = member.getModifiers().contains(Modifier.PROTECTED) ? "protected " : "";
    if (member.getModifiers().contains(Modifier.STATIC)) {
      prefix += "static ";
    }
    if (member instanceof ExecutableElement method && type instanceof ExecutableType call) {
      var parameters = new java.util.StringJoiner(", ");
      var types = call.getParameterTypes();
      for (int i = 0; i < types.size(); i++) {
        String parameter = types.get(i).toString();
        if (method.isVarArgs() && i == types.size() - 1) {
          parameter = parameter.substring(0, parameter.length() - 2) + "...";
        }
        var label = method.getParameters().get(i).getSimpleName().toString();
        parameters.add(label.matches("arg[0-9]+") ? parameter : parameter + " " + label);
      }
      if (!call.getTypeVariables().isEmpty()) {
        prefix +=
            call.getTypeVariables().stream()
                .map(v ->
                    v.getUpperBound().toString().equals("java.lang.Object")
                        ? v.toString()
                        : v + " extends " + v.getUpperBound())
                .collect(Collectors.joining(", ", "<", "> "));
      }
      var exceptions = call.getThrownTypes();
      var suffix =
          exceptions.isEmpty()
              ? ""
              : exceptions.stream()
                  .map(Object::toString)
                  .collect(Collectors.joining(", ", " throws ", ""));
      var result = method.getKind() == ElementKind.CONSTRUCTOR ? "" : call.getReturnType() + " ";
      return prefix + result + name + "(" + parameters + ")" + suffix;
    }
    return prefix + type + " " + name;
  }

  private List<? extends Element> members(TypeElement type) {
    return javac.getElements().getAllMembers(type).stream()
        .filter(m -> visible(type, m))
        .filter(m ->
            m.getKind() == ElementKind.METHOD
                || m.getKind().isField()
                || (m.getKind() == ElementKind.CONSTRUCTOR
                    && m.getEnclosingElement().equals(type)
                    && !type.getModifiers().contains(Modifier.ABSTRACT)))
        .filter(m -> !m.getEnclosingElement().toString().equals("java.lang.Object"))
        .toList();
  }

  // Resolve actual uses, including fluent calls, static imports and method references.
  // Keep exact overloads in the index so the CLI never needs to parse Java on lookup.
  private final class Uses extends TreePathScanner<Void, Void> {
    private final Trees trees = Trees.instance(javac);
    private final Set<String> owners = new LinkedHashSet<>();
    private final String name;

    Uses(String name) {
      this.name = name;
    }

    private void recordUse() {
      var symbol = trees.getElement(getCurrentPath());
      if (symbol == null) {
        return;
      }
      var owner = symbol instanceof TypeElement ? symbol : symbol.getEnclosingElement();
      if (owner instanceof TypeElement type
          && types.containsKey(type.getQualifiedName().toString())) {
        owners.add(type.getQualifiedName().toString());
        if (symbol != owner) {
          examplesByMember.computeIfAbsent(symbol, _ -> new LinkedHashSet<>()).add(name);
        }
      }
    }

    @Override
    public Void visitImport(ImportTree tree, Void unused) {
      return null;
    }

    @Override
    public Void visitIdentifier(IdentifierTree tree, Void unused) {
      recordUse();
      return super.visitIdentifier(tree, unused);
    }

    @Override
    public Void visitMemberSelect(MemberSelectTree tree, Void unused) {
      recordUse();
      return super.visitMemberSelect(tree, unused);
    }

    @Override
    public Void visitMemberReference(MemberReferenceTree tree, Void unused) {
      recordUse();
      return super.visitMemberReference(tree, unused);
    }

    @Override
    public Void visitNewClass(NewClassTree tree, Void unused) {
      recordUse();
      return super.visitNewClass(tree, unused);
    }
  }

  private final Map<Element, Set<String>> examplesByMember = new HashMap<>();

  private void write(
      Path output, Iterable<? extends CompilationUnitTree> units, Map<Path, Example> sources)
      throws IOException {
    var gson = new Gson();
    var directory = new ArrayList<Symbol>();
    var folder = Files.createDirectories(output.resolve("symbols"));
    var examples = new ArrayList<Example.Summary>();
    for (var unit : units) {
      var task = sources.get(Path.of(unit.getSourceFile().toUri()));
      var uses = new Uses(task.name());
      uses.scan(unit, null);
      examples.add(
          new Example.Summary(
              task.name(), List.copyOf(uses.owners), task.guidance(), task.group()));
    }
    Files.writeString(output.resolve("examples.json"), gson.toJson(examples));
    for (var entry : types.entrySet()) {
      var receiver = entry.getValue();
      var owner = (DeclaredType) receiver.asType();
      var members = members(receiver);
      var factories =
          ElementFilter.methodsIn(members).stream()
              .filter(m -> m.getModifiers().contains(Modifier.STATIC))
              .filter(m -> receiver.equals(javac.getTypes().asElement(m.getReturnType())))
              .map(IndexBuilder::memberName)
              .distinct()
              .sorted()
              .toList();
      var signatures =
          members.stream()
              .map(m ->
                  new Signature(
                      memberName(m),
                      signature(owner, m),
                      List.copyOf(examplesByMember.getOrDefault(m, Set.of()))))
              .distinct()
              .sorted(Comparator.comparing(Signature::declaration))
              .toList();
      var names = signatures.stream().map(Signature::member).distinct().sorted().toList();
      var module = javac.getElements().getModuleOf(receiver).getQualifiedName().toString();
      directory.add(new Symbol(entry.getKey(), module, names, factories));
      Files.writeString(folder.resolve(entry.getKey() + ".json"), gson.toJson(signatures));
    }
    Files.writeString(output.resolve("symbols.json"), gson.toJson(directory));
  }

  public static void main(String... args) throws IOException, InterruptedException {
    var output = Path.of(args[0]);
    var compiler = ToolProvider.getSystemJavaCompiler();
    var modules =
        "dev.nthings.tessera.markdown,dev.nthings.tessera.browser,org.jspecify,"
            + "com.google.errorprone.annotations,java.desktop";
    var diagnostics = new DiagnosticCollector<JavaFileObject>();
    var options =
        List.of(
            "-proc:none",
            "-parameters",
            "--module-path",
            System.getProperty("java.class.path"),
            "--limit-modules",
            modules,
            "--add-modules",
            modules);
    try (var files = compiler.getStandardFileManager(null, null, null)) {
      var sources = new java.util.LinkedHashMap<Path, Example>();
      Example.TASKS.forEach(
          example -> sources.put(output.resolve(example.path()).toAbsolutePath(), example));
      var task =
          (JavacTask)
              compiler.getTask(
                  null,
                  files,
                  diagnostics,
                  options,
                  null,
                  files.getJavaFileObjectsFromPaths(sources.keySet()));
      var units = task.parse();
      task.analyze();
      for (var diagnostic : diagnostics.getDiagnostics()) {
        if (diagnostic.getKind() == Diagnostic.Kind.ERROR) {
          throw new IllegalStateException(diagnostic.toString());
        }
      }
      new IndexBuilder(task).write(output, units, sources);
    }
    Reference.writeTools(Path.of(args[2]));
    var build = new Packaged.Build(args[1], revision());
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
