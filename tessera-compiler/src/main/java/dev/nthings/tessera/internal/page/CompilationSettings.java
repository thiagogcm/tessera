package dev.nthings.tessera.internal.page;

import dev.nthings.tessera.asset.OutputMode;
import dev.nthings.tessera.components.ThemeContrast;
import dev.nthings.tessera.css.ScopeBlock;
import dev.nthings.tessera.css.Theme;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.internal.css.StyleSheet;
import dev.nthings.tessera.page.CompilationException;
import java.util.List;
import java.util.Objects;

/// The configuration of one `Compiler`, shared by its page and site compilations.
///
/// - `documentStyles`: base rules added to every document
/// - `sources`: whether the output includes captured Java locations
/// - `warnings`: the editorial rules reported as warnings
///
/// Throws [CompilationException] if `theme` fails WCAG AA text contrast.
public record CompilationSettings(
    Theme theme,
    OutputMode output,
    ScopeBlock documentStyles,
    boolean sources,
    WarningPolicy warnings) {
  public CompilationSettings {
    Objects.requireNonNull(output);
    Objects.requireNonNull(documentStyles);
    Objects.requireNonNull(warnings);
    var failures = ThemeContrast.check(theme);
    if (!failures.isEmpty()) {
      throw new CompilationException(failures);
    }
  }

  /// Adds the document styles to `styles` and reports the contrast failures of their themes.
  public void addDocumentStyles(StyleSheet styles, List<Diagnostic> diagnostics) {
    styles.registerDocument(
        documentStyles, nested -> diagnostics.addAll(ThemeContrast.check(nested)));
  }

  /// The default theme and no document styles, without sources or warnings.
  public static CompilationSettings of(OutputMode output) {
    return new CompilationSettings(Theme.defaults(), output, _ -> {}, false, WarningPolicy.STRICT);
  }

  public CompilationSettings withTheme(Theme replacement) {
    return new CompilationSettings(replacement, output, documentStyles, sources, warnings);
  }

  public CompilationSettings withOutput(OutputMode replacement) {
    return new CompilationSettings(theme, replacement, documentStyles, sources, warnings);
  }

  public CompilationSettings withDocumentStyles(ScopeBlock replacement) {
    return new CompilationSettings(theme, output, replacement, sources, warnings);
  }

  public CompilationSettings withSources(boolean include) {
    return new CompilationSettings(theme, output, documentStyles, include, warnings);
  }

  public CompilationSettings withWarnings(WarningPolicy replacement) {
    return new CompilationSettings(theme, output, documentStyles, sources, replacement);
  }
}
