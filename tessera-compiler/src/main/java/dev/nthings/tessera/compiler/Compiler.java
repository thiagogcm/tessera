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
import dev.nthings.tessera.inspect.SourceTracking;
import dev.nthings.tessera.internal.page.CompilationSettings;
import dev.nthings.tessera.internal.page.PageCompiler;
import dev.nthings.tessera.internal.site.Evidence;
import dev.nthings.tessera.internal.site.SiteCompiler;
import dev.nthings.tessera.page.CompilationException;
import dev.nthings.tessera.page.CompiledPage;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.page.PublicationSizes;
import dev.nthings.tessera.site.CompiledSite;
import dev.nthings.tessera.site.SiteDefinition;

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
/// propagate unchanged. [Inspector] explains what a compiler does with a page.
public final class Compiler {
  private static final Compiler FOR_PAGE =
      new Compiler(CompilationSettings.of(OutputMode.inline()));
  private static final Compiler FOR_SITE =
      new Compiler(CompilationSettings.of(OutputMode.external("/assets")));

  final CompilationSettings settings;

  private Compiler(CompilationSettings settings) {
    this.settings = settings;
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
    return new Compiler(settings.withTheme(theme));
  }

  /// Returns a compiler with `outputMode` and this compiler's theme.
  @CheckReturnValue
  public Compiler withOutputMode(OutputMode outputMode) {
    return new Compiler(settings.withOutput(outputMode));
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
    return new Compiler(settings.withDocumentStyles(styles));
  }

  /// Include captured Java locations and allow instrumented Web Images in local output. Defaults to
  /// false, even for documents authored under [SourceTracking]. Use [SourceTracking#run] around
  /// authoring and compilation to collect the locations.
  @CheckReturnValue
  public Compiler withSources(boolean include) {
    return new Compiler(settings.withSources(include));
  }

  /// Reports this editorial rule as a warning for content marked by the same origin handle. Calls
  /// accumulate. Every other source and every other rule stays strict. Successful results expose
  /// the warnings. On failure they remain in [CompilationException#diagnostics()].
  @CheckReturnValue
  public Compiler withWarning(ContentOrigin origin, EditorialRule rule) {
    return new Compiler(settings.withWarnings(settings.warnings().with(origin, rule)));
  }

  /// Compiles `document` with this compiler's theme and output mode, throwing
  /// [CompilationException] on authoring errors. Publish every returned asset at its path (inline
  /// output has none) and apply the response headers to the page when serving it.
  public CompiledPage compile(PageDocument document) {
    return PageCompiler.compile(document, settings, false).page();
  }

  /// Compiles every route of `site` into one [CompiledSite] using this compiler's theme and output
  /// mode, throwing [CompilationException] on authoring errors. The pages of a site share their
  /// files, so the output mode must be external; throws IllegalStateException for inline output.
  public CompiledSite compile(SiteDefinition site) {
    return SiteCompiler.compile(site, settings, Evidence.NONE).site();
  }

  /// The compiled page or site alongside the size report for that exact output.
  public record Measured<T>(T output, PublicationSizes sizes) {}

  /// Compiles a standalone page once and reports its published bytes, including the contributions
  /// of any scripts, styles and Wasm images embedded in the HTML.
  public Measured<CompiledPage> compileWithSizes(PageDocument document) {
    var result = PageCompiler.compile(document, settings, true);
    return new Measured<>(result.page(), result.sizes().orElseThrow());
  }

  /// Compiles the site once and reports the size of every published file, including shared assets
  /// and deployment metadata.
  public Measured<CompiledSite> compileWithSizes(SiteDefinition site) {
    var result = SiteCompiler.compile(site, settings, new Evidence(_ -> false, true));
    return new Measured<>(result.site(), result.sizes().orElseThrow());
  }
}
