package dev.nthings.tessera.compiler;

import dev.nthings.tessera.diagnostic.StyleReport;
import dev.nthings.tessera.inspect.PageTree;
import dev.nthings.tessera.inspect.PageTree.Node;
import dev.nthings.tessera.inspect.PageTree.Raw;
import dev.nthings.tessera.inspect.PageTree.Tag;
import dev.nthings.tessera.inspect.PageTree.Text;
import dev.nthings.tessera.inspect.SourceTracking;
import dev.nthings.tessera.internal.css.CssAccess;
import dev.nthings.tessera.internal.document.DocumentPayload;
import dev.nthings.tessera.internal.engine.LinkedNode;
import dev.nthings.tessera.internal.page.PageCompiler;
import dev.nthings.tessera.internal.page.PreparedPage;
import dev.nthings.tessera.internal.page.WarningPolicy;
import dev.nthings.tessera.internal.site.Evidence;
import dev.nthings.tessera.internal.site.SiteCompilation;
import dev.nthings.tessera.internal.site.SiteCompiler;
import dev.nthings.tessera.page.CompilationException;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.CompiledSite;
import dev.nthings.tessera.site.SiteDefinition;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

/// Explains what a [Compiler] does with a page: the elements it lays out, the style declarations
/// behind each rule, and both beside the published site. It applies the compiler's theme, document
/// styles and editorial policy, does not run a browser, and throws [CompilationException] on
/// authoring errors.
public final class Inspector {
  private final Compiler compiler;

  private Inspector(Compiler compiler) {
    this.compiler = Objects.requireNonNull(compiler);
  }

  public static Inspector of(Compiler compiler) {
    return new Inspector(compiler);
  }

  /// Lays out and validates one document. Wrap the authoring and this call in [SourceTracking#run]
  /// to include Java call sites in the result.
  public PageTree tree(PageDocument document) {
    var page = prepare(document);
    return new PageTree(convert(page.headNodes()), convert(page.bodyNodes()), page.warnings());
  }

  /// Builds and validates one page with declaration tracing enabled. Construct the elements inside
  /// `build` so their authoring lines and previous values are available. A prebuilt element still
  /// reports its emitted styles. The supplier runs once. Style callbacks run as for ordinary
  /// compilation. The report covers document, theme, component and utility rules.
  public StyleReport styles(Supplier<PageDocument> build) {
    return traced(() -> {
      var settings = compiler.settings;
      var page = prepare(build.get());
      var diagnostics = new ArrayList<>(page.warnings());
      settings.addDocumentStyles(page.styles(), diagnostics);
      WarningPolicy.requireNoErrors(diagnostics);
      return page.styles().report(settings.theme(), page.warnings());
    });
  }

  /// Published output and authored declarations for one route in that exact build.
  public record RouteInspection(CompiledSite site, String documentUri, StyleReport styles) {}

  /// Builds and compiles the site once with declaration tracing enabled. An unknown route returns
  /// empty. Only the selected page and shared document styles contribute placements to the report.
  public Optional<RouteInspection> route(Supplier<SiteDefinition> build, String route) {
    return traced(() -> {
      var definition = build.get();
      return definition
          .route(route)
          .map(selected -> {
            var result =
                compile(definition, new Evidence(candidate -> candidate == selected, false));
            return new RouteInspection(
                result.site(),
                selected.documentUri().toString(),
                Objects.requireNonNull(result.styles().get(selected.path().value())));
          });
    });
  }

  /// Every page and its declaration history from one inspection build. Keys are route paths
  /// matching [CompiledSite#pages()].
  public record SiteInspection(CompiledSite site, Map<String, StyleReport> styles) {
    public SiteInspection {
      styles = Map.copyOf(styles);
    }
  }

  /// Traces all routes in a single pass on the authoring thread. Each route receives the shared
  /// document declarations and its own placements, including previous writes.
  public SiteInspection site(Supplier<SiteDefinition> build) {
    var result = traced(() -> compile(build.get(), new Evidence(_ -> true, false)));
    return new SiteInspection(result.site(), result.styles());
  }

  /// Traces every route and measures the same output, including the authoring attributes.
  public Compiler.Measured<SiteInspection> siteWithSizes(Supplier<SiteDefinition> build) {
    var result = traced(() -> compile(build.get(), new Evidence(_ -> true, true)));
    return new Compiler.Measured<>(
        new SiteInspection(result.site(), result.styles()), result.sizes().orElseThrow());
  }

  private SiteCompilation compile(SiteDefinition site, Evidence evidence) {
    return SiteCompiler.compile(site, compiler.settings.withSources(true), evidence);
  }

  private static <R> R traced(Supplier<R> work) {
    return SourceTracking.run(true, () -> CssAccess.get().inspect(work));
  }

  private PreparedPage prepare(PageDocument document) {
    return PageCompiler.prepare(document, compiler.settings.withSources(true));
  }

  private static List<Node> convert(List<LinkedNode<DocumentPayload>> nodes) {
    var converted = new ArrayList<Node>(nodes.size());
    convert(nodes, converted);
    return converted;
  }

  /// Converts `nodes` into `converted`, emitting each group's children in its place.
  private static void convert(List<LinkedNode<DocumentPayload>> nodes, List<Node> converted) {
    for (var node : nodes) {
      switch (node) {
        case LinkedNode.Group<DocumentPayload> group -> convert(group.children(), converted);
        case LinkedNode.Text(var content) -> converted.add(new Text(content));
        case LinkedNode.Special<DocumentPayload> raw -> {
          switch (raw.payload()) {
            case DocumentPayload.Html(var html) -> converted.add(new Raw(html.length()));
            case DocumentPayload.Script(var type, var source) ->
                converted.add(
                    new Tag(
                        "script",
                        List.of(),
                        null,
                        Map.of("type", type),
                        List.of(new Text(source))));
            case DocumentPayload.MountHost _ ->
                throw new IllegalStateException("A mount host is an element");
          }
        }
        case LinkedNode.Tag<DocumentPayload> tag -> {
          var location = tag.location();
          converted.add(
              new Tag(
                  tag.tag().tagName(),
                  location.components(),
                  location.source(),
                  tag.attributes(),
                  convert(tag.children())));
        }
      }
    }
  }
}
