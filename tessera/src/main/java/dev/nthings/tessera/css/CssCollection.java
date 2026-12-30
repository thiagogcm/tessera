package dev.nthings.tessera.css;

import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.diagnostic.StyleRule;
import dev.nthings.tessera.internal.css.ContrastPair;
import dev.nthings.tessera.internal.css.CssAccess;
import dev.nthings.tessera.internal.foundation.Fnv1a64;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/// Names authored styles by structural hashes and serializes them on demand, so the stylesheet
/// serializes each distinct rule once however many elements and scopes register it.
final class CssCollection extends CssAccess {

  @Override
  public <T> T inspect(Supplier<T> work) {
    return StyleHistory.inspect(work);
  }

  @Override
  public @Nullable Body element(Declarations style, Uses uses) {
    return style.isEmpty() ? null : body(style::writeBody, uses);
  }

  @Override
  public ScopeRules scope(ScopeBlock configure, Uses uses) {
    var scope = new ScopeStyle();
    configure.configure(scope);
    return new ScopeRules(body(scope::write, uses), scope.placesRoot(), scope.placesContent());
  }

  @Override
  public @Nullable Body document(ScopeBlock configure, Uses uses) {
    var document = ScopeStyle.document();
    configure.configure(document);
    return body(document::write, uses);
  }

  /// The body `styles` writes, or null when it writes nothing. The hash and the text come from the
  /// same walk, so equal hashes mean equal text.
  private static @Nullable Body body(Consumer<CssSink> styles, Uses uses) {
    var hash = new CssSink.Hash(uses);
    styles.accept(hash);
    if (hash.isEmpty()) {
      return null;
    }
    var history = StyleHistory.current();
    var inspection = history == null ? null : new InspectionSink(history);
    if (inspection != null) {
      styles.accept(inspection);
    }
    return new Body(
        Fnv1a64.toBase36Hash(hash.value()),
        () -> {
          var text = new CssSink.Text();
          styles.accept(text);
          return text.toString();
        },
        inspection == null ? List.of() : inspection.snapshot(),
        hash.hasVerbatimRules());
  }

  @Override
  public List<Diagnostic> contrast(Theme theme, List<ContrastPair> pairs) {
    return theme.contrast(pairs);
  }

  @Override
  public StyleRule themeRule(Theme theme) {
    return theme.rule();
  }

  @Override
  public String tokens(Theme theme) {
    var css = new StringBuilder();
    theme.declarations().forEach(declaration -> css.append(declaration).append(';'));
    return css.toString();
  }

  @Override
  public String embeddedTheme(Theme theme) {
    var sink = new CssSink.Text();
    new Declarations().theme(theme).writeBody(sink);
    return sink.toString();
  }

  @Override
  public String darkTokens(Theme theme) {
    var css = new StringBuilder();
    theme.darkDeclarations().forEach(declaration -> css.append(declaration).append(';'));
    return css.toString();
  }

  @Override
  public void writeLiveShape(
      Declarations live, Declarations into, Map<String, String> values, Consumer<String> register) {
    live.writeLiveShape(into, values, register);
  }

  @Override
  public boolean hasAspectRatio(Declarations style) {
    return style.hasAspectRatio();
  }

  @Override
  public boolean stretchesToRatio(Declarations style) {
    return style.stretchesToRatio();
  }

  @Override
  public boolean hasGeneratedBox(Declarations style) {
    return style.hasGeneratedBox();
  }

  @Override
  public boolean isContentFrame(Declarations style) {
    return style.isContentFrame();
  }

  @Override
  public boolean needsColumn(Declarations style) {
    return style.needsColumn();
  }

  @Override
  public void viewTransition(Declarations style, String name, @Nullable String transitionClass) {
    style.viewTransition(name, transitionClass);
  }
}
