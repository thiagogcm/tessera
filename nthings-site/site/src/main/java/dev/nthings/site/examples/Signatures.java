package dev.nthings.site.examples;

import module java.base;

import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.TypeParameterElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.ExecutableType;
import javax.lang.model.type.IntersectionType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.type.TypeVariable;
import javax.lang.model.type.WildcardType;

/// Writes types and declarations as an example would, without packages.
final class Signatures {
  /// The longest declaration that stays on one line.
  private static final int WIDTH = 52;

  /// The most components of a record that its declaration lists.
  private static final int COMPONENTS = 6;

  private Signatures() {}

  /// The name of `type` inside its package, such as `Span.Kind`.
  static String name(Element type) {
    var outer = type.getEnclosingElement();
    return outer instanceof TypeElement
        ? name(outer) + "." + type.getSimpleName()
        : type.getSimpleName().toString();
  }

  static String type(TypeMirror type) {
    return type(type, Set.of());
  }

  /// `within` holds the captured wildcards whose bound this type is part of. The bound of `Self<?>`
  /// names the wildcard again when the type is declared as `Self<T extends Self<T>>`.
  private static String type(TypeMirror type, Set<Element> within) {
    var nullable =
        type.getAnnotationMirrors().stream().anyMatch(Signatures::isNullable) ? "@Nullable " : "";
    return nullable
        + switch (type) {
          case DeclaredType declared -> name(declared.asElement()) + arguments(declared, within);
          case ArrayType array -> type(array.getComponentType(), within) + "[]";
          case WildcardType wildcard when wildcard.getExtendsBound() != null ->
              "? extends " + type(wildcard.getExtendsBound(), within);
          case WildcardType wildcard when wildcard.getSuperBound() != null ->
              "? super " + type(wildcard.getSuperBound(), within);
          case WildcardType _ -> "?";
          case TypeVariable variable when within.contains(variable.asElement()) -> "?";
          case TypeVariable variable when isCaptured(variable) -> {
            var outer = new HashSet<>(within);
            outer.add(variable.asElement());
            yield type(variable.getUpperBound(), outer);
          }
          case TypeVariable variable -> variable.asElement().getSimpleName().toString();
          case IntersectionType all ->
              all.getBounds().stream()
                  .map(bound -> type(bound, within))
                  .collect(Collectors.joining(" & "));
          default -> type.getKind().name().toLowerCase(java.util.Locale.ROOT);
        };
  }

  private static String arguments(DeclaredType type, Set<Element> within) {
    var arguments = type.getTypeArguments();
    return arguments.isEmpty()
        ? ""
        : arguments.stream()
            .map(argument -> type(argument, within))
            .collect(Collectors.joining(", ", "<", ">"));
  }

  static boolean isCaptured(TypeVariable type) {
    return type.asElement().getSimpleName().toString().startsWith("<captured");
  }

  private static boolean isNullable(AnnotationMirror annotation) {
    return annotation.getAnnotationType().asElement().getSimpleName().contentEquals("Nullable");
  }

  /// The declaration of a type, without what it extends. A record with many components leaves them
  /// out.
  static String of(TypeElement type) {
    return of(type, COMPONENTS);
  }

  /// The declaration of a type, with the components of a record that has at most `components`.
  static String of(TypeElement type, int components) {
    var kind = kind(type);
    var declaration = (kind.equals("annotation") ? "@interface" : kind) + " " + name(type);
    if (type.getModifiers().contains(Modifier.SEALED)) {
      declaration = "sealed " + declaration;
    }
    declaration += parameters(type.getTypeParameters()).strip();
    if (type.getKind() != ElementKind.RECORD) {
      return declaration;
    }
    if (type.getRecordComponents().size() > components) {
      return declaration + "(\u2026)";
    }
    var listed =
        type.getRecordComponents().stream()
            .map(component -> type(component.asType()) + " " + component.getSimpleName())
            .toList();
    return list(declaration, listed, "");
  }

  static String kind(TypeElement type) {
    return switch (type.getKind()) {
      case INTERFACE -> "interface";
      case ENUM -> "enum";
      case RECORD -> "record";
      case ANNOTATION_TYPE -> "annotation";
      default -> "class";
    };
  }

  /// The declaration of a method with the types it has in `type`. `names` are those of its
  /// parameters, or empty when they are not known.
  static String of(ExecutableElement method, ExecutableType type, List<String> names) {
    var isConstructor = method.getKind() == ElementKind.CONSTRUCTOR;
    var start =
        (method.getModifiers().contains(Modifier.STATIC) ? "static " : "")
            + parameters(method.getTypeParameters())
            + (isConstructor
                ? name(method.getEnclosingElement())
                : type(type.getReturnType()) + " " + method.getSimpleName());
    var parameters = new ArrayList<String>();
    for (var i = 0; i < type.getParameterTypes().size(); i++) {
      var parameter = type(type.getParameterTypes().get(i));
      if (method.isVarArgs() && i == type.getParameterTypes().size() - 1) {
        parameter = parameter.substring(0, parameter.length() - 2) + "...";
      }
      parameters.add(names.isEmpty() ? parameter : parameter + " " + names.get(i));
    }
    var thrown = type.getThrownTypes().stream().map(Signatures::type).toList();
    return list(start, parameters, thrown.isEmpty() ? "" : " throws " + String.join(", ", thrown));
  }

  static String of(VariableElement variable, TypeMirror type) {
    if (variable.getKind() == ElementKind.ENUM_CONSTANT) {
      return name(variable.getEnclosingElement()) + "." + variable.getSimpleName();
    }
    return (variable.getModifiers().contains(Modifier.STATIC) ? "static " : "")
        + type(type)
        + " "
        + variable.getSimpleName();
  }

  private static String parameters(List<? extends TypeParameterElement> parameters) {
    if (parameters.isEmpty()) {
      return "";
    }
    return parameters.stream()
        .map(parameter -> {
          var bounds =
              parameter.getBounds().stream()
                  .map(Signatures::type)
                  .filter(bound -> !bound.equals("Object"))
                  .collect(Collectors.joining(" & "));
          return parameter.getSimpleName() + (bounds.isEmpty() ? "" : " extends " + bounds);
        })
        .collect(Collectors.joining(", ", "<", "> "));
  }

  /// `start(items)end`, with each item on its own line when one line would be too long.
  private static String list(String start, List<String> items, String end) {
    var line = start + "(" + String.join(", ", items) + ")" + end;
    return line.length() <= WIDTH || items.isEmpty()
        ? line
        : start + "(\n    " + String.join(",\n    ", items) + ")" + end;
  }

  /// `type` without type arguments, as the documentation of Java writes it in the address of a
  /// method.
  static String erased(TypeMirror type, boolean qualified) {
    return switch (type) {
      case DeclaredType declared ->
          qualified
              ? declared.asElement().toString()
              : declared.asElement().getSimpleName().toString();
      case ArrayType array -> erased(array.getComponentType(), qualified) + "[]";
      case TypeVariable variable -> variable.asElement().getSimpleName().toString();
      default -> type.getKind() == TypeKind.ERROR ? "?" : type(type);
    };
  }

  static String erasedParameters(ExecutableElement method, boolean qualified) {
    return method.getParameters().stream()
        .map(parameter -> erased(parameter.asType(), qualified))
        .collect(Collectors.joining(","));
  }

  /// `text` with the simple names of the types that it names in full.
  static String withoutPackages(String text) {
    return text.replaceAll("\\b(?:[a-z]\\w*\\.)+(?=[A-Z])", "");
  }
}
