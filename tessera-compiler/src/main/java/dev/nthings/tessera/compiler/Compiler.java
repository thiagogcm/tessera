package dev.nthings.tessera.compiler;

import com.google.errorprone.annotations.CheckReturnValue;
import dev.nthings.tessera.css.Theme;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/// Immutable compiler configuration pairing a [Theme] with an [OutputMode]. Start from [#forPage()]
/// (default theme, inline CSS and scripts) or [#forSite()] (default theme, external assets under
/// `/assets`), refine with [#withTheme(Theme)] and [#withOutputMode(OutputMode)], and compile pages
/// or sites.
///
/// A compiler accepts only a theme that passes [Theme#contrastDiagnostics()]: creating one with any
/// other theme, as [#withTheme(Theme)] does, throws [CompilationException] with the theme's
/// `theme-contrast` diagnostics, before any page is compiled.
///
/// [#compile(PageDocument)] and [#compile(SiteDefinition)] throw [CompilationException] on
/// authoring errors, carrying every collected diagnostic. Exceptions thrown by expand callbacks
/// propagate unchanged.
public final class Compiler {
  private final Theme theme;
  private final OutputMode outputMode;

  private static final Compiler FOR_PAGE = new Compiler(Theme.defaults(), OutputMode.inline());
  private static final Compiler FOR_SITE =
      new Compiler(Theme.defaults(), OutputMode.external(OutputMode.DEFAULT_EXTERNAL_BASE));

  /// Throws [CompilationException] if `theme` fails WCAG AA text contrast.
  private Compiler(Theme theme, OutputMode outputMode) {
    var failures = theme.contrastDiagnostics();
    if (!failures.isEmpty()) {
      throw new CompilationException(failures);
    }
    this.theme = Objects.requireNonNull(theme);
    this.outputMode = Objects.requireNonNull(outputMode);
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
    return new Compiler(theme, outputMode);
  }

  /// Returns a compiler with `outputMode` and this compiler's theme.
  @CheckReturnValue
  public Compiler withOutputMode(OutputMode outputMode) {
    return new Compiler(theme, outputMode);
  }

  /// Compiles `document` with this compiler's theme and output mode, throwing
  /// [CompilationException] on authoring errors. Publish every returned asset at its path (inline
  /// output has none) and apply the response headers to the page when serving it.
  public CompiledPage compile(PageDocument document) {
    return PageCompiler.compile(document, theme, outputMode);
  }

  /// Compiles every route of `site` into one [CompiledSite] using this compiler's theme and output
  /// mode, throwing [CompilationException] on authoring errors. The pages of a site share their
  /// files, so the output mode must be external; throws IllegalStateException for inline output.
  public CompiledSite compile(SiteDefinition site) {
    return switch (outputMode) {
      case OutputMode.External external -> SiteCompiler.compile(site, theme, external);
      case OutputMode.Inline() ->
          throw new IllegalStateException(
              "Inline output holds one standalone page: compile a site with"
                  + " OutputMode.external(assetBase)");
    };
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

  public Theme theme() {
    return theme;
  }

  public OutputMode outputMode() {
    return outputMode;
  }

  @Override
  public boolean equals(@Nullable Object other) {
    return this == other
        || (other instanceof Compiler that
            && Objects.equals(theme, that.theme)
            && Objects.equals(outputMode, that.outputMode));
  }

  @Override
  public int hashCode() {
    return Objects.hash(theme, outputMode);
  }
}
