package dev.nthings.tessera.compiler;

import com.google.errorprone.annotations.CheckReturnValue;
import dev.nthings.tessera.asset.OutputMode;
import dev.nthings.tessera.components.ThemeContrast;
import dev.nthings.tessera.css.ScopeBlock;
import dev.nthings.tessera.css.ScopeStyle;
import dev.nthings.tessera.css.StyleBlock;
import dev.nthings.tessera.css.Theme;
import dev.nthings.tessera.diagnostic.ContentOrigin;
import dev.nthings.tessera.diagnostic.EditorialRule;
import dev.nthings.tessera.diagnostic.StyleReport;
import dev.nthings.tessera.inspect.PageTree;
import dev.nthings.tessera.inspect.SourceTracking;
import dev.nthings.tessera.internal.css.CssAccess;
import dev.nthings.tessera.internal.css.StyleSheet;
import dev.nthings.tessera.internal.page.PageCompiler;
import dev.nthings.tessera.internal.page.WarningPolicy;
import dev.nthings.tessera.internal.resource.BundlePublication;
import dev.nthings.tessera.internal.site.SiteCompiler;
import dev.nthings.tessera.page.CompilationException;
import dev.nthings.tessera.page.CompiledPage;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.CompiledSite;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import java.util.ArrayList;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/// Immutable compiler configuration pairing a [Theme] with an [OutputMode]. Start from [#forPage()]
/// (default theme, inline CSS and scripts) or [#forSite()] (default theme, external assets under
/// `/assets`), refine with [#withTheme(Theme)] and [#withOutputMode(OutputMode)], and compile pages
/// or sites.
///
/// A compiler accepts only a theme that passes [ThemeContrast#check(Theme)]: creating one with any
/// other theme, as [#withTheme(Theme)] does, throws [CompilationException] with the theme's
/// `theme-contrast` diagnostics, before any page is compiled.
///
/// [#compile(PageDocument)] and [#compile(SiteDefinition)] throw [CompilationException] on
/// authoring errors, carrying every collected diagnostic. Exceptions thrown by expand callbacks
/// propagate unchanged.
public final class Compiler {
  private final Theme theme;
  private final OutputMode outputMode;
  private final ScopeBlock documentStyles;
  private final boolean sources;
  private final WarningPolicy warnings;

  private static final Compiler FOR_PAGE =
      new Compiler(Theme.defaults(), OutputMode.inline(), _ -> {}, false, WarningPolicy.STRICT);
  private static final Compiler FOR_SITE =
      new Compiler(
          Theme.defaults(), OutputMode.external("/assets"), _ -> {}, false, WarningPolicy.STRICT);

  /// Throws [CompilationException] if `theme` fails WCAG AA text contrast.
  private Compiler(
      Theme theme,
      OutputMode outputMode,
      ScopeBlock documentStyles,
      boolean sources,
      WarningPolicy warnings) {
    PageCompiler.requireContrast(theme);
    this.sources = sources;
    this.warnings = warnings;
    this.theme = Objects.requireNonNull(theme);
    this.outputMode = Objects.requireNonNull(outputMode);
    this.documentStyles = Objects.requireNonNull(documentStyles);
  }

  /// Compiler configured for a standalone page: [Theme#defaults()] and [OutputMode#inline()].
  public static Compiler forPage() {
    return FOR_PAGE;
  }

  /// Compiler configured for a multi-page site: [Theme#defaults()] and
  /// [OutputMode#external(String)] (`"/assets"`).
  public static Compiler forSite() {
    return FOR_SITE;
  }

  /// Returns a compiler with `theme` and this compiler's output mode. Throws [CompilationException]
  /// if `theme` fails WCAG AA text contrast.
  @CheckReturnValue
  public Compiler withTheme(Theme theme) {
    return new Compiler(theme, outputMode, documentStyles, sources, warnings);
  }

  /// Returns a compiler with `outputMode` and this compiler's theme.
  @CheckReturnValue
  public Compiler withOutputMode(OutputMode outputMode) {
    return new Compiler(theme, outputMode, documentStyles, sources, warnings);
  }

  /// Returns a compiler that adds the rules of `styles` to every document, for what no component
  /// owns: the `<html>` element ([ScopeStyle#root(StyleBlock)]), `body`, `::selection` or
  /// `:target`. They are written in the base layer without a scope, so any component or element
  /// style wins over them. The rules replace the ones of an earlier call.
  ///
  /// ```java
  /// Compiler.forSite()
  ///     .withDocumentStyles(
  ///         document ->
  ///             document
  ///                 .root(s -> s.scrollPaddingBlockStart(CssLength.rem(5)))
  ///                 .select("::selection", s -> s.bg(Tokens.ACCENT_PRIMARY)));
  /// ```
  @CheckReturnValue
  public Compiler withDocumentStyles(ScopeBlock styles) {
    return new Compiler(theme, outputMode, styles, sources, warnings);
  }

  /// Include captured Java locations and allow instrumented Web Images in local output. Defaults to
  /// false, even for documents authored under [SourceTracking]. Use [SourceTracking#run] around
  /// authoring and compilation to collect the locations.
  @CheckReturnValue
  public Compiler withSources(boolean include) {
    return sources == include
        ? this
        : new Compiler(theme, outputMode, documentStyles, include, warnings);
  }

  /// Reports this editorial rule as a warning for content marked by the same origin handle. Calls
  /// accumulate. Every other source and every other rule stays strict. Successful results expose
  /// the warnings. On failure they remain in [CompilationException#diagnostics()].
  @CheckReturnValue
  public Compiler withWarning(ContentOrigin origin, EditorialRule rule) {
    return new Compiler(theme, outputMode, documentStyles, sources, warnings.with(origin, rule));
  }

  /// Lays out and validates one document using this compiler's editorial policy. Use
  /// [SourceTracking] to include Java call sites in the result.
  public PageTree explainTree(PageDocument document) {
    return PageCompiler.tree(document, warnings);
  }

  /// Compiles `document` with this compiler's theme and output mode, throwing
  /// [CompilationException] on authoring errors. Publish every returned asset at its path (inline
  /// output has none) and apply the response headers to the page when serving it.
  public CompiledPage compile(PageDocument document) {
    return PageCompiler.compile(document, theme, documentStyles, outputMode, sources, warnings);
  }

  /// Compiles every route of `site` into one [CompiledSite] using this compiler's theme and output
  /// mode, throwing [CompilationException] on authoring errors. The pages of a site share their
  /// files, so the output mode must be external; throws IllegalStateException for inline output.
  public CompiledSite compile(SiteDefinition site) {
    return compile(site, new StyleSheet(), null);
  }

  /// Published output and authored declarations for one route in that exact build.
  public record SiteInspection(CompiledSite site, String documentUri, StyleReport styles) {}

  /// Evaluate the site once with declaration tracking enabled. An unknown route returns empty. Only
  /// the selected page and shared document styles contribute placements to the report.
  public Optional<SiteInspection> inspectSite(Supplier<SiteDefinition> build, String route) {
    return SourceTracking.run(
        true,
        () ->
            CssAccess.get()
                .inspect(() -> {
                  var definition = build.get();
                  return definition
                      .route(route)
                      .map(selected -> {
                        var styles = new StyleSheet();
                        var site = withSources(true).compile(definition, styles, selected);
                        return new SiteInspection(
                            site,
                            selected.documentUri().toString(),
                            styles.report(theme, site.warnings(selected.path().value())));
                      });
                }));
  }

  private CompiledSite compile(SiteDefinition site, StyleSheet styles, @Nullable SiteRoute traced) {
    return switch (outputMode) {
      case OutputMode.External external ->
          SiteCompiler.compile(
              site, theme, documentStyles, external, styles, traced, sources, warnings);
      case OutputMode.Inline() ->
          throw new IllegalStateException(
              "Inline output holds one standalone page: compile a site with"
                  + " OutputMode.external(assetBase)");
    };
  }

  /// Builds and validates one page with declaration tracing enabled. Construct the elements inside
  /// `build` so their authoring lines and previous values are available. A prebuilt element still
  /// reports its emitted styles. The supplier runs once. Style callbacks run as for ordinary
  /// compilation. The report covers document, theme, component and utility rules. It does not run a
  /// browser.
  public StyleReport explainStyles(Supplier<PageDocument> build) {
    return SourceTracking.run(
        true,
        () ->
            CssAccess.get()
                .inspect(() -> {
                  var document = build.get();
                  var page =
                      PageCompiler.prepare(
                          document,
                          null,
                          document.seo().canonicalUrl(),
                          new BundlePublication(outputMode, true),
                          warnings);
                  var diagnostics = new ArrayList<>(page.warnings());
                  page.styles()
                      .registerDocument(
                          documentStyles,
                          nested -> diagnostics.addAll(ThemeContrast.check(nested)));
                  WarningPolicy.requireNoErrors(diagnostics);
                  return page.styles().report(theme, page.warnings());
                }));
  }
}
