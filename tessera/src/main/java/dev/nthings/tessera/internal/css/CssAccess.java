package dev.nthings.tessera.internal.css;

import dev.nthings.tessera.css.Declarations;
import dev.nthings.tessera.css.ScopeBlock;
import dev.nthings.tessera.css.Theme;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.diagnostic.StyleRule;
import dev.nthings.tessera.internal.foundation.Registration;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/// Collection and lowering operations implemented alongside the package-private CSS serializer.
public abstract class CssAccess {
  // Initializing Theme installs the CSS package's accessor.
  private static final Registration<CssAccess> REGISTERED =
      new Registration<>("CSS accessor", Theme::defaults);

  protected CssAccess() {}

  /// The body of one element or scope rule, named by the base-36 structural hash of the styles it
  /// serializes: equal styles get equal hashes without serializing them. `css` serializes the body
  /// from those styles, so the stylesheet calls it only for a hash it does not hold yet, before the
  /// styles can change.
  public record Body(String hash, Supplier<String> css, List<StyleRule> rules, boolean verbatim) {}

  /// Collects declaration history and structured rules only within this callback.
  public abstract <T> T inspect(Supplier<T> work);

  /// The rules of one id scope. `body` is null when the scope has none. `placesRoot` tells whether
  /// they settle the grid column of the scope's root, and `placesContent` whether they may do so
  /// for elements below it.
  public record ScopeRules(@Nullable Body body, boolean placesRoot, boolean placesContent) {}

  /// Receives what a style refers to beyond its own declarations.
  public interface Uses {
    /// An `@keyframes` rule of one of its animations.
    void keyframes(String rule);

    /// A theme whose tokens it sets.
    void theme(Theme theme);
  }

  /// Everything `style` emits, or null when it emits nothing.
  public abstract @Nullable Body element(Declarations style, Uses uses);

  /// The rules `configure` writes into a fresh id scope.
  public abstract ScopeRules scope(ScopeBlock configure, Uses uses);

  /// The rules `configure` writes for a whole document, or null when it writes none.
  public abstract @Nullable Body document(ScopeBlock configure, Uses uses);

  /// The WCAG AA failures of `theme` over `pairs`, computed once for one theme and list.
  public abstract List<Diagnostic> contrast(Theme theme, List<ContrastPair> pairs);

  /// The root custom properties, in the order in which the theme emits them.
  public abstract StyleRule themeRule(Theme theme);

  public abstract String tokens(Theme theme);

  /// The complete nested theme body, shared with element styles and used as the mount key.
  public abstract String embeddedTheme(Theme theme);

  /// Dark-scheme custom property overrides for non-color `lightDark(...)` tokens, or empty string.
  public abstract String darkTokens(Theme theme);

  public abstract void writeLiveShape(
      Declarations live, Declarations into, Map<String, String> values, Consumer<String> register);

  public abstract boolean hasAspectRatio(Declarations style);

  /// Whether an image with `style` stretches to a fixed ratio whatever the ratio of its file.
  public abstract boolean stretchesToRatio(Declarations style);

  /// Whether `style` writes a `::before` or `::after`, in any condition.
  public abstract boolean hasGeneratedBox(Declarations style);

  /// Whether `style` lays out children on the columns of a content frame or one of its bands.
  public abstract boolean isContentFrame(Declarations style);

  /// Whether an element with `style` takes a grid cell without choosing its column.
  public abstract boolean needsColumn(Declarations style);

  public abstract void viewTransition(
      Declarations style, String name, @Nullable String transitionClass);

  public static void register(CssAccess access) {
    REGISTERED.register(access);
  }

  public static CssAccess get() {
    return REGISTERED.get();
  }
}
