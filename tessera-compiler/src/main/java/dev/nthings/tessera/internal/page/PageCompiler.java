package dev.nthings.tessera.internal.page;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.asset.OutputMode;
import dev.nthings.tessera.components.ThemeContrast;
import dev.nthings.tessera.core.HtmlTag;
import dev.nthings.tessera.core.TagName;
import dev.nthings.tessera.css.ScopeBlock;
import dev.nthings.tessera.css.Theme;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.diagnostic.Location;
import dev.nthings.tessera.document.PageAddress;
import dev.nthings.tessera.inspect.PageTree;
import dev.nthings.tessera.inspect.PageTree.Node;
import dev.nthings.tessera.inspect.PageTree.Raw;
import dev.nthings.tessera.inspect.PageTree.Tag;
import dev.nthings.tessera.inspect.PageTree.Text;
import dev.nthings.tessera.internal.engine.DiagnosticSink;
import dev.nthings.tessera.internal.engine.LinkedNode;
import dev.nthings.tessera.internal.engine.ViewValidation;
import dev.nthings.tessera.internal.resource.BundlePublication;
import dev.nthings.tessera.internal.resource.PageResources;
import dev.nthings.tessera.page.CompilationException;
import dev.nthings.tessera.page.CompiledPage;
import dev.nthings.tessera.page.PageDocument;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/// The page phases: [#prepare] lays out and validates, [HtmlWriter#emit] writes HTML. [#compile]
/// runs both for one page; `SiteCompiler` validates every page before emitting any.
public final class PageCompiler {
  // Children of these elements cannot be active div mounts in the parsed document.
  private static final Set<TagName> MOUNT_UNAVAILABLE =
      Set.of(
          HtmlTag.TEMPLATE,
          HtmlTag.TEXTAREA,
          HtmlTag.IFRAME,
          HtmlTag.STYLE,
          HtmlTag.SELECT,
          HtmlTag.OPTION,
          HtmlTag.OPTGROUP,
          HtmlTag.SELECTEDCONTENT);

  private PageCompiler() {}

  /// Throws [CompilationException] if `theme` fails WCAG AA text contrast.
  public static void requireContrast(Theme theme) {
    var failures = ThemeContrast.check(theme);
    if (!failures.isEmpty()) {
      throw new CompilationException(failures);
    }
  }

  /// Reports `color-scheme-toggle-locked` when a page uses a color scheme picker with a theme
  /// locked to a single scheme.
  public static void checkColorSchemeToggle(
      Theme theme, PreparedPage page, List<Diagnostic> diagnostics) {
    if (theme.colorScheme() == dev.nthings.tessera.css.ColorScheme.LIGHT_DARK) {
      return;
    }
    var toggleScript = dev.nthings.tessera.internal.authoring.BundledBehavior.COLOR_SCHEME.script();
    if (page.scripts().stream().anyMatch(script -> script.id().equals(toggleScript))) {
      diagnostics.add(
          Diagnostic.error(
              "color-scheme-toggle-locked",
              "ColorSchemeToggle or ColorSchemeSelect has no effect with a theme locked to "
                  + theme.colorScheme().toCss(),
              "Use ColorScheme.LIGHT_DARK on the theme, or remove the color scheme control.",
              locate(Location.ROOT, page.document(), page.address()),
              null));
    }
  }

  public static CompiledPage compile(
      PageDocument document,
      Theme theme,
      ScopeBlock documentStyles,
      OutputMode outputMode,
      boolean sources,
      WarningPolicy warnings) {
    var page =
        prepare(
            document,
            null,
            document.seo().canonicalUrl(),
            new BundlePublication(outputMode, sources),
            warnings);
    var diagnostics = new ArrayList<>(page.warnings());
    page.styles()
        .registerDocument(
            documentStyles, nested -> diagnostics.addAll(ThemeContrast.check(nested)));
    var css = page.styles().render(theme);
    checkColorSchemeToggle(theme, page, diagnostics);
    var assets = List.<Asset>of();
    PageResources resources;
    switch (outputMode) {
      case OutputMode.External external -> {
        resources = PageResources.external(css, external, page.scripts());
        assets =
            Stream.concat(resources.assets().stream(), page.bundleAssets().stream())
                .distinct()
                .toList();
      }
      case OutputMode.Inline() ->
          resources =
              PageResources.inline(
                  css,
                  page.scripts(),
                  (location, rule, message, fix) ->
                      diagnostics.add(Diagnostic.error(rule, message, fix, location, null)));
    }
    WarningPolicy.requireNoErrors(diagnostics);
    return new CompiledPage(
        HtmlWriter.emit(page, resources, null, List.of(), null),
        css,
        assets,
        page.responseHeaders(outputMode, resources),
        diagnostics);
  }

  /// Lays out and validates `document`, published at `address` (null for a standalone page) with
  /// `canonicalUrl` for its canonical link and `og:url`, without emitting HTML. Throws
  /// [CompilationException] if the document has authoring errors.
  public static PreparedPage prepare(
      PageDocument document,
      @Nullable PageAddress address,
      @Nullable URI canonicalUrl,
      BundlePublication bundles,
      WarningPolicy warnings) {
    var pass = new DocumentPass(document, address, canonicalUrl, bundles);
    var layout = pass.layout();
    var body = layout.bodyNodes();
    var head = layout.headNodes();
    var state = pass.expansion.state();
    var links = ViewValidation.checkDocument(body, head, warnings.documentValidator(state));
    if (pass.bootstrap() != null) {
      validateMounts(body, state, false);
      validateMounts(head, state, true);
    }
    var diagnostics =
        state.diagnostics().stream().map(issue -> locate(issue, document, address)).toList();
    WarningPolicy.requireNoErrors(diagnostics);
    return new PreparedPage(
        document,
        address,
        canonicalUrl,
        pass.styles,
        body,
        head,
        state.ids(),
        links,
        state.transitions(),
        layout.headings(),
        pass.scripts(),
        pass.bundleAssets(),
        pass.bootstrap(),
        diagnostics);
  }

  /// `location` within `document`, naming its route when it has an `address`, and its title.
  static Location locate(Location location, PageDocument document, @Nullable PageAddress address) {
    return new Location(
        address == null ? null : address.routePath(),
        document.title(),
        location.components(),
        location.tag(),
        location.domId(),
        location.source());
  }

  static Diagnostic locate(
      Diagnostic diagnostic, PageDocument document, @Nullable PageAddress address) {
    var first = diagnostic.firstOccurrence();
    return new Diagnostic(
        diagnostic.rule(),
        diagnostic.message(),
        diagnostic.fix(),
        locate(diagnostic.location(), document, address),
        first == null ? null : locate(first, document, address),
        diagnostic.severity());
  }

  public static PageTree tree(PageDocument document, WarningPolicy warnings) {
    var page =
        prepare(
            document,
            null,
            document.seo().canonicalUrl(),
            new BundlePublication(OutputMode.inline(), true),
            warnings);
    return new PageTree(convert(page.headNodes()), convert(page.bodyNodes()), page.warnings());
  }

  private static List<Node> convert(List<LinkedNode<String>> nodes) {
    var converted = new ArrayList<Node>(nodes.size());
    convert(nodes, converted);
    return converted;
  }

  /// Converts `nodes` into `converted`, emitting each group's children in its place.
  private static void convert(List<LinkedNode<String>> nodes, List<Node> converted) {
    for (var node : nodes) {
      switch (node) {
        case LinkedNode.Group<String> group -> convert(group.children(), converted);
        case LinkedNode.Text(var content) -> converted.add(new Text(content));
        case LinkedNode.Special<String> raw -> converted.add(new Raw(raw.payload().length()));
        case LinkedNode.Tag<String> tag -> {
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

  private static void validateMounts(
      List<LinkedNode<String>> nodes, DiagnosticSink reporter, boolean forbidden) {
    for (var node : nodes) {
      switch (node) {
        case LinkedNode.Tag<String> tag -> {
          var mount = tag.attributes().containsKey(BundlePublication.MOUNT_ATTRIBUTE);
          if (mount && forbidden) {
            reporter.report(
                tag.location(),
                "wasm-mount-placement",
                "Wasm mounts must be independent hosts in the body",
                "Place the mount outside the head, other mounts, and elements that cannot contain an active host.");
          }
          validateMounts(
              tag.children(),
              reporter,
              forbidden || mount || MOUNT_UNAVAILABLE.contains(tag.tag()));
        }
        case LinkedNode.Group<String> group ->
            validateMounts(group.children(), reporter, forbidden);
        default -> {}
      }
    }
  }
}
