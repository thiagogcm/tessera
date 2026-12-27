package dev.nthings.tessera.css;

import dev.nthings.tessera.internal.css.CssAccess;
import dev.nthings.tessera.internal.foundation.Fnv1a64;
import java.util.Map;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/// Names authored styles by structural hashes and serializes them on demand, so the stylesheet
/// serializes each distinct rule once however many elements and scopes register it.
final class CssCollection extends CssAccess {

  @Override
  public @Nullable Body element(Declarations style, Consumer<String> keyframes) {
    return body(style::writeBody, keyframes);
  }

  @Override
  public ScopeRules scope(ScopeBlock configure, Consumer<String> keyframes) {
    var scope = new ScopeStyle();
    configure.configure(scope);
    return new ScopeRules(body(scope::write, keyframes), scope.placesRoot(), scope.placesContent());
  }

  @Override
  public @Nullable Body document(ScopeBlock configure, Consumer<String> keyframes) {
    var document = ScopeStyle.document();
    configure.configure(document);
    return body(document::write, keyframes);
  }

  /// The body `styles` writes, or null when it writes nothing. The hash and the text come from the
  /// same walk, so equal hashes mean equal text.
  private static @Nullable Body body(Consumer<CssSink> styles, Consumer<String> keyframes) {
    var hash = new CssSink.Hash(keyframes);
    styles.accept(hash);
    if (hash.isEmpty()) {
      return null;
    }
    return new Body(
        Fnv1a64.toBase36Hash(hash.value()),
        () -> {
          var text = new CssSink.Text();
          styles.accept(text);
          return text.toString();
        });
  }

  @Override
  public String tokens(Theme theme) {
    var css = new StringBuilder();
    theme.declarations().forEach(declaration -> css.append(declaration).append(';'));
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
