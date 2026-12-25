package dev.nthings.site.examples;

import com.sun.source.doctree.ParamTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.ModifiersTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.DocTrees;
import com.sun.source.util.JavacTask;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.PackageElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.ExecutableType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.type.TypeVariable;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;
import org.jspecify.annotations.Nullable;

/// Describes what the names of a compilation stand for.
final class Describer {
  /// Where a jar is in a Maven repository, and a class in it.
  private static final Pattern JAR =
      Pattern.compile(".*/repository/(.+)/([^/]+)/([^/]+)/\\2-\\3\\.jar!/(.+)\\.class");

  private static final int JAVA = Runtime.version().feature();

  private final DocTrees trees;
  private final Elements elements;
  private final Types types;
  private final Codebase codebase;
  private final JdkSources jdk;
  private final Map<String, String> guides;
  private final String files;
  private final Set<String> examples;

  /// `guides` holds the page that explains a type, by its name. `files` is the address of the files
  /// of `codebase`, and `examples` the packages of the examples.
  Describer(
      JavacTask task,
      Codebase codebase,
      JdkSources jdk,
      Map<String, String> guides,
      String files,
      Set<String> examples) {
    this.trees = DocTrees.instance(task);
    this.elements = task.getElements();
    this.types = task.getTypes();
    this.codebase = codebase;
    this.jdk = jdk;
    this.guides = guides;
    this.files = files;
    this.examples = examples;
  }

  /// Describes `element` as a member of `receiver`, or returns `null` when there is nothing to
  /// tell, as for a type that the example itself declares.
  @Nullable Card describe(Element element, @Nullable TypeMirror receiver) {
    return switch (element) {
      case TypeElement type -> isOfExample(type) ? null : type(type);
      case ExecutableElement method -> method(method, receiver);
      case VariableElement variable when variable.getEnclosingElement() instanceof TypeElement -> {
        yield isOfExample(variable) ? local(variable) : field(variable, receiver);
      }
      case VariableElement variable -> local(variable);
      default -> null;
    };
  }

  private Card type(TypeElement type) {
    return new Card(
        Signatures.kind(type),
        elements.getPackageOf(type).getQualifiedName().toString(),
        Signatures.of(type),
        about(type),
        guide(type),
        reference(type));
  }

  private Card method(ExecutableElement method, @Nullable TypeMirror receiver) {
    var isStatic = method.getModifiers().contains(Modifier.STATIC);
    var type = (ExecutableType) (isStatic ? method.asType() : member(method, receiver));
    var owner = (TypeElement) method.getEnclosingElement();
    var own = isOfExample(method);
    var about = about(method);
    if (about.isEmpty()
        && declared(method.getReturnType()) instanceof TypeElement returned
        && file(returned) != null) {
      about = introduce(returned);
    }
    return new Card(
        method.getKind() == ElementKind.CONSTRUCTOR
            ? "constructor"
            : isStatic ? "static method" : "method",
        own ? "outside this example" : Signatures.name(owner),
        codebase.withoutTests(Signatures.of(method, type, parameters(method))),
        about,
        null,
        own ? null : reference(method));
  }

  private Card field(VariableElement field, @Nullable TypeMirror receiver) {
    var isConstant =
        field.getKind() == ElementKind.ENUM_CONSTANT
            || field.getModifiers().containsAll(Set.of(Modifier.STATIC, Modifier.FINAL));
    return new Card(
        isConstant ? "constant" : "field",
        Signatures.name(field.getEnclosingElement()),
        Signatures.of(field, member(field, receiver)),
        about(field),
        null,
        reference(field));
  }

  /// A variable tells about its type.
  private Card local(VariableElement variable) {
    var type = variable.asType();
    var declared = declared(type);
    var known = declared != null && !isOfExample(declared) ? type(declared) : null;
    return new Card(
        variable.getKind() == ElementKind.PARAMETER ? "parameter" : "variable",
        variable.getKind().isField() ? "outside this example" : known == null ? "" : known.home(),
        codebase.withoutTests(Signatures.of(variable, type)),
        declared == null ? List.of() : introduce(declared),
        known == null ? null : known.guide(),
        known == null ? null : known.reference());
  }

  /// The description of `type`, for something that has this type.
  private List<Card.Text> introduce(TypeElement type) {
    var about = isOfExample(type) ? List.<Card.Text>of() : about(type);
    if (about.isEmpty()) {
      return about;
    }
    var named = new ArrayList<Card.Text>();
    named.add(new Card.Text(Signatures.name(type), true));
    named.add(new Card.Text(": ", false));
    named.addAll(about);
    return List.copyOf(named);
  }

  private TypeMirror member(Element element, @Nullable TypeMirror receiver) {
    var type = receiver;
    while (type instanceof TypeVariable variable) {
      type = variable.getUpperBound();
    }
    return type instanceof DeclaredType declared
            && types.isSubtype(
                types.erasure(declared), types.erasure(element.getEnclosingElement().asType()))
        ? types.asMemberOf(declared, element)
        : element.asType();
  }

  /// Whether the code of the project has `element`. The compiler adds some, such as the `values()`
  /// of an enum.
  boolean isInSource(Element element) {
    return trees.getPath(element) != null;
  }

  /// The first sentence about a package.
  List<Card.Text> about(PackageElement element) {
    return Sentence.of(trees.getDocCommentTree(element));
  }

  private static @Nullable TypeElement declared(TypeMirror type) {
    return switch (type) {
      // Only the build of the project knows it. Every class type of the compiler is an `ErrorType`,
      // so its kind has to tell.
      case DeclaredType _ when type.getKind() == TypeKind.ERROR -> null;
      case DeclaredType declared -> (TypeElement) declared.asElement();
      case ArrayType array -> declared(array.getComponentType());
      case TypeVariable variable -> declared(variable.getUpperBound());
      default -> null;
    };
  }

  /// Whether an example declares `element` or takes it for granted. The tests of the project can
  /// declare what the examples take for granted.
  boolean isOfExample(Element element) {
    var file = file(element);
    return file == null
        ? examples.contains(elements.getPackageOf(element).getQualifiedName().toString())
        : file.isTest;
  }

  private static TypeElement top(Element element) {
    var top = element;
    while (!top.getEnclosingElement().getKind().equals(ElementKind.PACKAGE)) {
      top = top.getEnclosingElement();
    }
    return (TypeElement) top;
  }

  private Codebase.@Nullable File file(Element element) {
    return codebase.file(top(element).getQualifiedName().toString());
  }

  /// The module of the JDK that declares `element`, if one does.
  private @Nullable String module(Element element) {
    var module = elements.getModuleOf(element);
    var name = module == null ? "" : module.getQualifiedName().toString();
    return name.startsWith("java.") || name.startsWith("jdk.") ? name : null;
  }

  private @Nullable String guide(TypeElement type) {
    if (file(type) == null) {
      return null;
    }
    for (Element at = type; at instanceof TypeElement; at = at.getEnclosingElement()) {
      var guide = guides.get(Signatures.name(at));
      if (guide != null) {
        return guide;
      }
    }
    return null;
  }

  private List<String> parameters(ExecutableElement method) {
    var module = file(method) == null ? module(method) : null;
    if (module != null) {
      return jdk.find(module, method).parameters();
    }
    var names =
        method.getParameters().stream().map(name -> name.getSimpleName().toString()).toList();
    // A class file does not have to name them.
    return names.stream().anyMatch(name -> name.matches("arg\\d+")) ? List.of() : names;
  }

  /// The first sentence about `element`, which a method can take from the one it overrides.
  List<Card.Text> about(Element element) {
    var module = file(element) == null ? module(element) : null;
    var about =
        module == null
            ? Sentence.of(trees.getDocCommentTree(element))
            : Sentence.of(jdk.find(module, element).comment());
    if (!about.isEmpty() || !(element instanceof ExecutableElement method)) {
      return about;
    }
    about = component(method);
    return about.isEmpty() ? inherited(method, (TypeElement) method.getEnclosingElement()) : about;
  }

  /// What a record says about the component that `method` reads.
  private List<Card.Text> component(ExecutableElement method) {
    var comment = trees.getDocCommentTree(method.getEnclosingElement());
    if (comment == null || !method.getParameters().isEmpty()) {
      return List.of();
    }
    return comment.getBlockTags().stream()
        .filter(ParamTree.class::isInstance)
        .map(ParamTree.class::cast)
        .filter(tag -> tag.getName().getName().contentEquals(method.getSimpleName()))
        .findFirst()
        .map(tag -> Sentence.of(trees.getFirstSentence(tag.getDescription())))
        .orElse(List.of());
  }

  private List<Card.Text> inherited(ExecutableElement method, TypeElement in) {
    for (var parent : types.directSupertypes(in.asType())) {
      var type = (TypeElement) ((DeclaredType) parent).asElement();
      for (var member : type.getEnclosedElements()) {
        if (member instanceof ExecutableElement overridden
            && elements.overrides(method, overridden, (TypeElement) method.getEnclosingElement())) {
          return about(overridden);
        }
      }
      var about = inherited(method, type);
      if (!about.isEmpty()) {
        return about;
      }
    }
    return List.of();
  }

  /// The method of a library or of Java that `method` implements, if there is one.
  @Nullable ExecutableElement implemented(ExecutableElement method, TypeElement in) {
    for (var parent : types.directSupertypes(in.asType())) {
      var type = (TypeElement) ((DeclaredType) parent).asElement();
      for (var member : type.getEnclosedElements()) {
        if (member instanceof ExecutableElement overridden
            && !isOfExample(type)
            && elements.overrides(method, overridden, (TypeElement) method.getEnclosingElement())) {
          return overridden;
        }
      }
      var found = implemented(method, type);
      if (found != null) {
        return found;
      }
    }
    return null;
  }

  private Card.@Nullable Reference reference(Element element) {
    var file = file(element);
    if (file != null) {
      var line = line(element);
      return new Card.Reference(
          files + file.path + "#L" + line,
          file.path.substring(file.path.lastIndexOf("/") + 1) + ", line " + line);
    }
    var type =
        element instanceof TypeElement own ? own : (TypeElement) element.getEnclosingElement();
    var address =
        elements.getPackageOf(type).getQualifiedName().toString().replace(".", "/")
            + "/"
            + Signatures.name(type)
            + ".html"
            + anchor(element);
    var module = module(element);
    if (module != null) {
      return new Card.Reference(
          "https://docs.oracle.com/en/java/javase/" + JAVA + "/docs/api/" + module + "/" + address,
          "Java " + JAVA + " documentation");
    }
    var jar = JAR.matcher(String.valueOf(elements.getFileObjectOf(type).toUri()));
    return jar.matches()
        ? new Card.Reference(
            // The site has no page of its own for every version.
            "https://javadoc.io/doc/%s/%s/latest/%s"
                .formatted(jar.group(1).replace("/", "."), jar.group(2), address),
            jar.group(2) + " documentation")
        : null;
  }

  private static String anchor(Element element) {
    return switch (element) {
      case ExecutableElement method -> {
        var parameters = Signatures.erasedParameters(method, true);
        yield "#"
            + (method.getKind() == ElementKind.CONSTRUCTOR ? "%3Cinit%3E" : method.getSimpleName())
            + "("
            + (method.isVarArgs()
                ? parameters.substring(0, parameters.length() - 2) + "..."
                : parameters)
            + ")";
      }
      case VariableElement field -> "#" + field.getSimpleName();
      default -> "";
    };
  }

  /// The line that declares `element`, after its documentation and annotations.
  private long line(Element element) {
    var path = trees.getPath(element);
    if (path == null) {
      return line(element.getEnclosingElement());
    }
    var unit = path.getCompilationUnit();
    var tree = path.getLeaf();
    var positions = trees.getSourcePositions();
    var start = positions.getStartPosition(unit, tree);
    var modifiers = modifiers(tree);
    if (modifiers != null) {
      for (var annotation : modifiers.getAnnotations()) {
        start = Math.max(start, positions.getEndPosition(unit, annotation));
      }
    }
    var text = Objects.requireNonNull(file(element)).getCharContent(true);
    var at = (int) start;
    while (Character.isWhitespace(text.charAt(at))) {
      at++;
    }
    return unit.getLineMap().getLineNumber(at);
  }

  private static @Nullable ModifiersTree modifiers(Tree tree) {
    return switch (tree) {
      case ClassTree type -> type.getModifiers();
      case MethodTree method -> method.getModifiers();
      case VariableTree field -> field.getModifiers();
      default -> null;
    };
  }
}
