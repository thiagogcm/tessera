package dev.nthings.tessera.internal.css;

import dev.nthings.tessera.css.Declarations;
import dev.nthings.tessera.css.ScopeBlock;
import dev.nthings.tessera.css.Theme;
import dev.nthings.tessera.internal.foundation.Registration;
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
  public record Body(String hash, Supplier<String> css) {}

  /// Everything `style` emits, or null when it emits nothing. `keyframes` receives each
  /// `@keyframes` rule it uses.
  public abstract @Nullable Body element(Declarations style, Consumer<String> keyframes);

  /// The rules `configure` writes into a fresh id scope, or null when it writes none. `keyframes`
  /// receives each `@keyframes` rule they use.
  public abstract @Nullable Body scope(ScopeBlock configure, Consumer<String> keyframes);

  public abstract String tokens(Theme theme);

  public abstract void writeLiveShape(
      Declarations live, Declarations into, Map<String, String> values, Consumer<String> register);

  public abstract boolean hasAspectRatio(Declarations style);

  public abstract void viewTransition(
      Declarations style, String name, @Nullable String transitionClass);

  public static void register(CssAccess access) {
    REGISTERED.register(access);
  }

  public static CssAccess get() {
    return REGISTERED.get();
  }
}
