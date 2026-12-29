import com.sun.source.util.JavacTask;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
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
import javax.tools.ToolProvider;

/// Repository-only lookup. javac resolves members as seen by the caller, including inherited
/// generic methods whose declaring class is package-private.
class Api {
  private record Task(String example, String type, String words, String guidance) {
    String command() {
      return "just check-example " + example.toLowerCase(Locale.ROOT);
    }

    void show() throws IOException {
      var group = List.of("Counter", "Brush", "Monitor").contains(example) ? "live" : "static";
      var source = Path.of("examples", group, "example", example + ".java");
      System.out.println(guidance);
      System.out.println(source + "  |  " + command());
      System.out.println();
      System.out.print(Files.readString(source));
    }
  }

  private static final List<Task> TASKS =
      List.of(
          new Task(
              "Brush",
              "TimeBrush",
              "brush brushing linked selection zoom pan picking svg viewport drag sliders navigation",
              "Share a TimeNavigation across the brush and each native"
                  + " slider. See BuildDemo for linked views, history and filtering."),
          new Task(
              "Monitor",
              "RollingSeries",
              "monitor live dashboard streaming stream rolling series cursor crosshair gap gaps latency plot frame gridlines",
              "Use a PlotFrame for axes. Share a SeriesView and a TimeCursor across"
                  + " plots. See ServiceDemo for synchronized charts and a static table."),
          new Task(
              "Waterfall",
              "TimeWindow",
              "waterfall interval timeline visualization chart axis scales ticks",
              "Use stable interval keys and a shared TimeWindow for bars and picking. See"
                  + " WaterfallDemo in tessera-browser-showcase for interactive brushing."),
          new Task(
              "Diagnose",
              "CompilationException",
              "diagnose diagnostic diagnostics validation error",
              "Print Diagnostic.format() for the rule, source location and fix. Build the page"
                  + " inside SourceTracking.run to include Java line numbers."),
          new Task(
              "Listing",
              "CodeControls",
              "listing copy clipboard wrap codeblock",
              "Use CodeControls for document buttons. Copy uses CodeBlock.source(). Use wrapped()"
                  + " on the block to start with wrapping enabled."),
          new Task(
              "Capture",
              "TagHost",
              "host capture snapshot wrapping",
              "Configure the host and bind refs before wrapping. A wrapper keeps the current child"
                  + " list and shares the child objects."),
          new Task(
              "Crop",
              "Image",
              "image photo crop focal",
              "Apply styles to Image directly. Use element for refs and attributes. For a widget"
                  + " with multiple parts, see just api tabs."),
          new Task(
              "Responsive",
              "StyleRecipe",
              "responsive breakpoints container recipe presets compose scopeblock",
              "Put the container on an ancestor. Pass recipe::forSize to responsive. Compose"
                  + " document rules with ScopeBlock.andThen."),
          new Task(
              "Rail",
              "DocLayout",
              "rail sidebar doclayout",
              "Pass a configured TableOfContents to the layout. Its parts stay inside the outline"
                  + " scope."),
          new Task(
              "Trail",
              "Breadcrumbs",
              "breadcrumb breadcrumbs trail separator",
              "Use decorative content for the separator. The final link is the current page."),
          new Task(
              "Outline",
              "TableOfContents",
              "outline toc contents collapsible headings parent placement intoelement",
              "Wrap the nearest host with DocumentElement.of. Sections register their links during"
                  + " layout."),
          new Task(
              "Menu",
              "Drawer",
              "menu drawer modal dialog native command",
              "Use the drawer's triggerButton for a native command. Configure it before"
                  + " placement."),
          new Task(
              "Counter",
              "LiveElement",
              "counter live callback click onclick interaction backend",
              "Wrap the button in LiveElement. Pass root.update(change) to onClick to render after"
                  + " a change."),
          new Task(
              "Metadata",
              "SearchMetadata",
              "search metadata category keywords fetched indexed authored",
              "Attach the copy from withCategory with SiteRoute.withSearch. Style authored and"
                  + " indexed links independently."),
          new Task(
              "Inspect",
              "PageTree",
              "inspect explain trace source tree computed cascade",
              "Use PageTree for structure, explainStyles for Java writes and BrowserStyles for"
                  + " computed values. Open target/inspect-example.html after running the check."),
          new Task(
              "Metric",
              "ScopedComponent",
              "metric design system defaults overrides variants scopedcomponent builder",
              "Extend ScopedComponent for a fluent builder. Put optional presentation in"
                  + " defaultStyles and apply caller overrides with scopeStyles."),
          new Task(
              "Notice",
              "ComponentPart",
              "notice custom publish",
              "Declare parts on the component. Apply caller styles after defaults in"
                  + " configureScope."),
          new Task(
              "Tabs",
              "ContentTabs",
              "tabs tab selected part parts owner",
              "Use parts owned by ContentTabs in scopeStyles. Refine the selected tab with"
                  + " SELECTED_TAB."),
          new Task(
              "Site",
              "SiteDefinition",
              "site route routes link links pages navigation multipage",
              "Give each page a route. Compile the site together so the compiler checks local"
                  + " links across pages."),
          new Task(
              "Form",
              "Field",
              "form field select label hint validation invalid",
              "Wrap Select in Field to connect the control, label and hint. Use validation for"
                  + " a server error or error for browser validation."));

  private final JavacTask javac;
  private final Map<String, TypeElement> types = new TreeMap<>();

  private Api(JavacTask javac) {
    this.javac = javac;
    for (var name :
        List.of(
            "dev.nthings.tessera",
            "dev.nthings.tessera.compiler",
            "dev.nthings.tessera.browser",
            "dev.nthings.tessera.markdown")) {
      var module = javac.getElements().getModuleElement(name);
      if (module == null) throw new IllegalStateException("Missing module " + name);
      for (var directive : module.getDirectives()) {
        if (directive instanceof ModuleElement.ExportsDirective export
            && export.getTargetModules() == null) {
          collect(export.getPackage());
        }
      }
    }
    if (types.isEmpty()) throw new IllegalStateException("No exported Tessera types found");
  }

  private void collect(Element owner) {
    for (var type : ElementFilter.typesIn(owner.getEnclosedElements())) {
      if (type.getModifiers().contains(Modifier.PUBLIC)) {
        types.put(type.getQualifiedName().toString(), type);
        collect(type);
      }
    }
  }

  private List<TypeElement> matches(String name) {
    return types.entrySet().stream()
        .filter(e -> e.getKey().equals(name) || e.getKey().endsWith("." + name))
        .map(Map.Entry::getValue)
        .toList();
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
    if (member.getModifiers().contains(Modifier.STATIC)) prefix += "static ";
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
      if (method.isVarArgs()) parameters = parameters.replaceFirst("\\[\\]$", "...");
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

  private static boolean matchesMember(Element element, String pattern) {
    var name = element.getSimpleName();
    return pattern.endsWith("*")
        ? name.toString().startsWith(pattern.substring(0, pattern.length() - 1))
        : name.contentEquals(pattern);
  }

  private boolean owners(String member) {
    if (!javax.lang.model.SourceVersion.isIdentifier(member)) {
      System.err.println("Use an exact member name, e.g. just api '*.scopeStyles'");
      return false;
    }
    var owners =
        types.values().stream()
            .filter(type ->
                members(type).stream().anyMatch(m -> m.getSimpleName().contentEquals(member)))
            .toList();
    if (owners.isEmpty()) {
      System.err.println("No accessible member named " + member);
      return false;
    }
    owners.forEach(
        type -> System.out.println("just api " + type.getQualifiedName() + "." + member));
    return true;
  }

  private boolean describe(TypeElement type, String member) {
    var elements = javac.getElements();
    System.out.println("import " + type.getQualifiedName() + ";");
    System.out.println("requires " + elements.getModuleOf(type).getQualifiedName() + ";");
    var members = members(type);
    if (member.isEmpty()) {
      var names =
          members.stream().map(m -> m.getSimpleName().toString()).distinct().sorted().toList();
      System.out.println(
          "Members  "
              + String.join(", ", names.stream().limit(28).toList())
              + (names.size() > 28 ? " ... (" + names.size() + " total)" : ""));
      if (names.size() > 28) {
        System.out.println("All signatures  just api '" + type.getQualifiedName() + ".*'");
      }
      return true;
    }
    var signatures =
        members.stream()
            .filter(m -> matchesMember(m, member))
            .map(m -> signature((DeclaredType) type.asType(), m))
            .distinct()
            .sorted()
            .toList();
    if (signatures.isEmpty()) {
      var prefix = member.substring(0, Math.min(3, member.length()));
      var related =
          members.stream()
              .map(m -> m.getSimpleName().toString())
              .distinct()
              .filter(n -> n.regionMatches(true, 0, prefix, 0, prefix.length()))
              .sorted()
              .limit(5)
              .toList();
      System.err.println(
          "No accessible "
              + type.getSimpleName()
              + "."
              + member
              + ". Try just api "
              + type.getSimpleName());
      if (!related.isEmpty()) System.err.println("Related members  " + String.join(", ", related));
      return false;
    }
    signatures.forEach(System.out::println);
    return true;
  }

  private boolean lookup(String query) throws IOException {
    if (query.isEmpty()) {
      System.out.println(
          "Try just api rules, just api Button.styles or just api \"mobile page" + " outline\"");
      System.out.println(
          "Search  just api 'Button.st*', just api 'Button.*' or just api '*.scopeStyles'");
      TASKS.forEach(t ->
          System.out.println(
              t.example.toLowerCase(Locale.ROOT) + "  " + t.type + "  " + t.command()));
      return true;
    }
    if (query.equals("Button.onClick")) {
      System.out.println("Button has no onClick. Choose who handles the action.");
      System.out.println(
          "For a native dialog use Drawer.triggerButton or Button.command. See just api menu");
      System.out.println(
          "For Java use LiveElement.of(button).onClick(root.update(change)). See just api counter");
      return true;
    }
    if (query.startsWith("*.")) return owners(query.substring(2));
    String member = "";
    var candidates = matches(query);
    int dot = query.lastIndexOf('.');
    if (candidates.isEmpty() && dot > 0 && dot < query.length() - 1) {
      candidates = matches(query.substring(0, dot));
      member = query.substring(dot + 1);
    }
    if (candidates.size() > 1 && !member.isEmpty()) {
      var target = member;
      var owning =
          candidates.stream()
              .filter(type -> members(type).stream().anyMatch(m -> matchesMember(m, target)))
              .toList();
      if (!owning.isEmpty()) candidates = owning;
    }
    if (candidates.size() > 1) {
      System.err.println("Use a qualified name.");
      candidates.forEach(System.err::println);
      return false;
    }
    if (candidates.size() == 1) {
      var type = candidates.getFirst();
      if (!describe(type, member)) return false;
      for (var task : TASKS) {
        if (type.getSimpleName().contentEquals(task.type)) {
          if (member.isEmpty()) task.show();
          else System.out.println(task.command());
        }
      }
      return true;
    }
    var words =
        query.contains(".")
            ? List.<String>of()
            : Arrays.asList(query.toLowerCase(Locale.ROOT).split("\\W+"));
    // Prefer the most specific match. Declaration order breaks ties.
    Task best = null;
    long score = 0;
    for (var task : TASKS) {
      long hits = Arrays.stream(task.words.split(" ")).filter(words::contains).count();
      if (hits > score) {
        best = task;
        score = hits;
      }
    }
    if (best != null) {
      describe(matches(best.type).getFirst(), "");
      best.show();
      return true;
    }
    System.err.println("No matching type or task. Run just api for examples.");
    return false;
  }

  public static void main(String[] args) throws IOException {
    var compiler = ToolProvider.getSystemJavaCompiler();
    var options =
        List.of("-proc:none", "--module-path", args[0], "--add-modules", "ALL-MODULE-PATH");
    boolean found;
    try (var files = compiler.getStandardFileManager(null, null, null)) {
      var task = (JavacTask) compiler.getTask(null, files, null, options, null, List.of());
      System.out.println("Tessera " + args[1]);
      found = new Api(task).lookup(args[2].trim());
    }
    if (!found) System.exit(1);
  }
}
