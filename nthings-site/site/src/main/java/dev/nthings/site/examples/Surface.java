package dev.nthings.site.examples;

import com.sun.source.util.JavacTask;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import javax.lang.model.element.Element;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.Elements;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaFileObject;
import javax.tools.StandardLocation;
import javax.tools.ToolProvider;

/// What a project offers to its users: the public types in the packages that its modules export to
/// everyone. The compiler reads them from the code of the commit that is documented, so nothing
/// here is written by hand.
public record Surface(List<Package> packages) {
  /// A project without modules, or without code.
  public static final Surface NONE = new Surface(List.of());

  /// An exported package, with the module that exports it and the first sentence of its
  /// documentation, if it has any.
  public record Package(String name, String module, List<Card.Text> about, List<Type> types) {}

  /// A public type.
  ///
  /// @param name its name inside its package, such as `Span.Kind`
  /// @param card what it is, with every component of a record
  /// @param parents the types of the project that it extends or implements, by qualified name
  /// @param permits the types that a sealed one permits, by qualified name
  /// @param members its constructors, methods and constants, in the order of the source, without
  ///   those that the compiler adds and those of [Object]
  public record Type(
      String name, Card card, List<String> parents, List<String> permits, List<Card> members) {
    public String qualifiedName() {
      return card.home() + "." + name;
    }
  }

  private static final Set<String> OF_OBJECT = Set.of("equals", "hashCode", "toString");

  /// Reads the types of `codebase`. `guides` holds the page that explains a type, by its name, and
  /// `files` is the public address of the files of `codebase`.
  public static Surface of(Codebase codebase, Map<String, String> guides, String files) {
    var exports = codebase.exports();
    var sources = new ArrayList<JavaFileObject>();
    // One file names each package. The compiler finds the others when they are asked for, and does
    // not have to check them.
    exports
        .keySet()
        .forEach(name -> codebase.filesOf(name).stream().limit(1).forEach(sources::add));
    if (sources.isEmpty()) {
      return NONE;
    }
    var compiler =
        Objects.requireNonNull(
            ToolProvider.getSystemJavaCompiler(), "Reading the public types needs a JDK");
    // The project has a build of its own, which reports its problems.
    var problems = new DiagnosticCollector<JavaFileObject>();
    try (var standard = compiler.getStandardFileManager(problems, null, StandardCharsets.UTF_8);
        var jdk = new JdkSources(compiler)) {
      standard.setLocationFromPaths(StandardLocation.CLASS_PATH, Examples.classPath());
      var options = List.of("-proc:none", "-implicit:none", "-Xprefer:source");
      var task =
          (JavacTask)
              compiler.getTask(null, codebase.over(standard), problems, options, null, sources);
      task.analyze();
      var describer = new Describer(task, codebase, jdk, guides, files, Set.of());
      var reader = new Reader(task.getElements(), describer, exports.keySet());
      var packages = new ArrayList<Package>();
      exports.forEach((name, module) -> {
        var types = new ArrayList<Type>();
        var element = task.getElements().getPackageElement(name);
        if (element != null) {
          reader.addTypes(element, types);
          packages.add(new Package(name, module, describer.about(element), List.copyOf(types)));
        }
      });
      return new Surface(List.copyOf(packages));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private record Reader(Elements elements, Describer describer, Set<String> packages) {
    /// Adds the public types in `owner` by name, each before the types inside it.
    void addTypes(Element owner, List<Type> types) {
      owner.getEnclosedElements().stream()
          .filter(TypeElement.class::isInstance)
          .map(TypeElement.class::cast)
          .filter(
              type -> type.getModifiers().contains(Modifier.PUBLIC) && !describer.isOfExample(type))
          .sorted((a, b) -> a.getSimpleName().toString().compareTo(b.getSimpleName().toString()))
          .forEach(type -> {
            types.add(type(type));
            addTypes(type, types);
          });
    }

    private Type type(TypeElement type) {
      var card = card(type);
      var whole =
          new Card(
              card.kind(),
              card.home(),
              Signatures.of(type, Integer.MAX_VALUE),
              card.about(),
              card.guide(),
              card.reference());
      var parents = new ArrayList<TypeMirror>(type.getInterfaces());
      parents.addFirst(type.getSuperclass());
      return new Type(
          Signatures.name(type),
          whole,
          names(parents),
          names(type.getPermittedSubclasses()),
          type.getEnclosedElements().stream()
              .filter(this::isMember)
              .filter(member -> !isComponent(member) || !describer.about(member).isEmpty())
              .map(this::member)
              .toList());
    }

    /// Whether `member` only reads a component of a record, which its declaration lists.
    private boolean isComponent(Element member) {
      return member instanceof ExecutableElement method
          && elements.recordComponentFor(method) != null;
    }

    private Card card(Element element) {
      return Objects.requireNonNull(describer.describe(element, null));
    }

    /// A member with nothing about it but what its own documentation says.
    private Card member(Element element) {
      var card = card(element);
      return new Card(
          card.kind(),
          card.home(),
          card.signature(),
          describer.about(element),
          null,
          card.reference());
    }

    /// The names of the public types of the project among `types`.
    private List<String> names(List<? extends TypeMirror> types) {
      return types.stream()
          .filter(DeclaredType.class::isInstance)
          .map(type -> (TypeElement) ((DeclaredType) type).asElement())
          .filter(type ->
              type.getModifiers().contains(Modifier.PUBLIC)
                  && packages.contains(elements.getPackageOf(type).getQualifiedName().toString()))
          .map(type -> type.getQualifiedName().toString())
          .toList();
    }

    private boolean isMember(Element member) {
      var modifiers = member.getModifiers();
      if (!modifiers.contains(Modifier.PUBLIC) && !modifiers.contains(Modifier.PROTECTED)
          || elements.getOrigin(member) != Elements.Origin.EXPLICIT
          || !describer.isInSource(member) && !isComponent(member)) {
        return false;
      }
      return switch (member) {
        case ExecutableElement method ->
            !elements.isCanonicalConstructor(method)
                && !OF_OBJECT.contains(method.getSimpleName().toString());
        // The components of a record are elements of their own.
        case VariableElement field -> field.getKind().isField();
        default -> false;
      };
    }
  }
}
