package dev.nthings.tessera.compiler;

import com.google.errorprone.annotations.CheckReturnValue;
import dev.nthings.tessera.components.ThemeContrast;
import dev.nthings.tessera.css.ScopeBlock;
import dev.nthings.tessera.css.ScopeStyle;
import dev.nthings.tessera.css.StyleBlock;
import dev.nthings.tessera.css.Theme;
import dev.nthings.tessera.diagnostic.StyleReport;
import dev.nthings.tessera.internal.css.CssAccess;
import java.util.Objects;
import java.util.function.Supplier;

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

  private static final Compiler FOR_PAGE =
      new Compiler(Theme.defaults(), OutputMode.inline(), _ -> {});
  private static final Compiler FOR_SITE =
      new Compiler(Theme.defaults(), OutputMode.external("/assets"), _ -> {});

  /// Throws [CompilationException] if `theme` fails WCAG AA text contrast.
  private Compiler(Theme theme, OutputMode outputMode, ScopeBlock documentStyles) {
    requireContrast(theme);
    this.theme = Objects.requireNonNull(theme);
    this.outputMode = Objects.requireNonNull(outputMode);
    this.documentStyles = Objects.requireNonNull(documentStyles);
  }

  /// Throws [CompilationException] if `theme` fails WCAG AA text contrast.
  static void requireContrast(Theme theme) {
    var failures = ThemeContrast.check(theme);
    if (!failures.isEmpty()) {
      throw new CompilationException(failures);
    }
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
    return new Compiler(theme, outputMode, documentStyles);
  }

  /// Returns a compiler with `outputMode` and this compiler's theme.
  @CheckReturnValue
  public Compiler withOutputMode(OutputMode outputMode) {
    return new Compiler(theme, outputMode, documentStyles);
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
    return new Compiler(theme, outputMode, styles);
  }

  /// Compiles `document` with this compiler's theme and output mode, throwing
  /// [CompilationException] on authoring errors. Publish every returned asset at its path (inline
  /// output has none) and apply the response headers to the page when serving it.
  public CompiledPage compile(PageDocument document) {
    return PageCompiler.compile(document, theme, documentStyles, outputMode);
  }

  /// Compiles every route of `site` into one [CompiledSite] using this compiler's theme and output
  /// mode, throwing [CompilationException] on authoring errors. The pages of a site share their
  /// files, so the output mode must be external; throws IllegalStateException for inline output.
  public CompiledSite compile(SiteDefinition site) {
    return switch (outputMode) {
      case OutputMode.External external ->
          SiteCompiler.compile(site, theme, documentStyles, external);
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
                          new BundlePublication(outputMode));
                  page.styles().registerDocument(documentStyles, Compiler::requireContrast);
                  return page.styles().report(theme);
                }));
  }

  /// Lays out and validates `document` and returns its element tree instead of HTML. The theme and
  /// output mode do not affect the element tree.
  public static PageTree explain(PageDocument document) {
    var page =
        PageCompiler.prepare(
            document,
            null,
            document.seo().canonicalUrl(),
            new BundlePublication(OutputMode.inline()));
    return PageTree.of(page.headNodes(), page.bodyNodes());
  }
}
