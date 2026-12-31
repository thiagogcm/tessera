package dev.nthings.tessera.css;

import com.google.errorprone.annotations.CheckReturnValue;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.internal.css.ContrastPairs;
import dev.nthings.tessera.internal.css.CssAccess;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/// The values of the design tokens, emitted as custom properties on `:root` in `@layer theme`.
/// Immutable: start from [#defaults()] and override tokens with [#with(DesignToken, CssValue)],
/// which returns a new theme, then pass it to `Compiler.withTheme` or `BrowserRoot.mount`. Both
/// reject a theme whose text colors fall below WCAG AA contrast on the surfaces built-in components
/// draw them on, as [#contrastFailures()] checks.
///
/// ```java
/// var theme = Theme.defaults()
///     .with(Tokens.ACCENT_PRIMARY,
///         CssColor.lightDark(CssColor.oklch(50, 0.16, 150), CssColor.oklch(72, 0.16, 150)))
///     .with(Tokens.DENSITY, CssNumber.of(0.9))
///     .with(Tokens.RADIUS_XL, CssLength.rem(1));
/// ```
@CheckReturnValue
public final class Theme {

  private record Entry(DesignToken<?> token, CssValue value) {}

  /// The custom property of one token as CSS text, with its value in the dark scheme when that
  /// differs and the theme supports both.
  private record Emitted(String property, String value, @Nullable String dark) {}

  static {
    CssAccess.register(new CssCollection());
  }

  private static final Theme DEFAULTS = defaultTheme();

  private final Map<String, Entry> entries;
  private final ColorScheme colorScheme;

  /// The tokens as CSS text, and the contrast check. Both are computed on first use; a race
  /// computes the same immutable value twice at worst.
  private volatile @Nullable List<Emitted> emitted;

  private volatile @Nullable List<Diagnostic> contrastFailures;

  private Theme(Map<String, Entry> entries, ColorScheme colorScheme) {
    this.entries = entries;
    this.colorScheme = colorScheme;
  }

  /// Every token in [Tokens] at its default value, supporting both light and dark color schemes.
  public static Theme defaults() {
    return DEFAULTS;
  }

  /// The color schemes this theme supports. Defaults to [ColorScheme#LIGHT_DARK].
  public ColorScheme colorScheme() {
    return colorScheme;
  }

  /// A theme with the same token values restricted to `colorScheme` (or supporting both schemes
  /// with [ColorScheme#LIGHT_DARK]). Contrast checks run only against active schemes, and emitted
  /// reset rules lock `color-scheme` accordingly.
  public Theme withColorScheme(ColorScheme colorScheme) {
    return this.colorScheme == colorScheme ? this : new Theme(entries, colorScheme);
  }

  /// A theme where `token` has `value`, keeping its position; a token this theme does not define
  /// yet, such as one of your own, is added at the end. The value must be of the token's category.
  /// A token may take another token of its category, such as `with(Tokens.CONTROL_FG,
  /// Tokens.ACCENT_TEXT)`, to follow it. Throws IllegalArgumentException if the theme already has a
  /// token of a different category with the same name.
  public <V extends CssValue> Theme with(DesignToken<V> token, V value) {
    var existing = entries.get(token.name());
    if (existing != null && existing.token().getClass() != token.getClass()) {
      throw new IllegalArgumentException(
          "Token '--"
              + token.name()
              + "' is already a "
              + existing.token().getClass().getSimpleName()
              + " token");
    }
    var next = new LinkedHashMap<>(entries);
    next.put(token.name(), new Entry(token, value));
    return new Theme(next, colorScheme);
  }

  /// The WCAG AA text contrast failures of this theme as `theme-contrast` diagnostics, empty when
  /// it passes. Checks every text and surface pair that built-in components draw from color tokens,
  /// such as [Tokens#TEXT_MUTED] on [Tokens#SURFACE_SUBTLE] or a [Tone]'s label on its solid fill,
  /// against 4.5:1 in each supported color scheme. Token aliases, `light-dark()`, `sameHue`,
  /// `color-mix()` and `contrast-color()` resolve statically; a pair is skipped when a color
  /// depends on the page, such as `currentColor`, a token the theme does not define, or a cycle of
  /// token aliases.
  public List<Diagnostic> contrastFailures() {
    var known = contrastFailures;
    if (known == null) {
      known = ContrastCheck.diagnostics(this, ContrastPairs.ALL);
      contrastFailures = known;
    }
    return known;
  }

  /// Emits the entire theme on one element, including aliases, density-dependent lengths, and the
  /// theme's color scheme so a nested theme resets an ancestor's scheme.
  void applyTo(Declarations style) {
    style.use(this);
    style.colorScheme(colorScheme);
    emitTokens(style);
  }

  /// Emits every token, in theme order.
  void emitTokens(Declarations style) {
    for (var token : emitted()) {
      style.token(token.property(), token.value(), token.dark());
    }
  }

  /// The value this theme gives the token named `name`, or null if it does not define one.
  @Nullable CssValue value(String name) {
    var entry = entries.get(name);
    return entry == null ? null : entry.value();
  }

  private List<Emitted> emitted() {
    var known = emitted;
    if (known == null) {
      known = entries.values().stream().map(this::emit).toList();
      emitted = known;
    }
    return known;
  }

  /// A [SchemePair] emits the side of a locked scheme, or both sides when the theme follows the
  /// reader's.
  private Emitted emit(Entry entry) {
    var property = CustomProperty.named(entry.token().name()).toCss();
    var light = SchemePair.light(entry.value()).toCss();
    var dark = SchemePair.dark(entry.value()).toCss();
    return switch (colorScheme) {
      case LIGHT -> new Emitted(property, light, null);
      case DARK -> new Emitted(property, dark, null);
      case LIGHT_DARK -> new Emitted(property, light, dark.equals(light) ? null : dark);
    };
  }

  @Override
  public boolean equals(@Nullable Object other) {
    return other instanceof Theme theme
        && theme.colorScheme == colorScheme
        && theme.emitted().equals(emitted());
  }

  @Override
  public int hashCode() {
    return 31 * colorScheme.hashCode() + emitted().hashCode();
  }

  @Override
  public String toString() {
    var style = new Declarations();
    emitTokens(style);
    var body = style.toCssBlockBody();
    return colorScheme == ColorScheme.LIGHT_DARK
        ? body
        : "color-scheme:" + colorScheme.toCss() + ";" + body;
  }

  private static Theme defaultTheme() {
    var entries = new LinkedHashMap<String, Entry>();
    for (var token : Tokens.ALL) {
      entries.put(token.name(), new Entry(token, token.defaultValue()));
    }
    return new Theme(entries, ColorScheme.LIGHT_DARK);
  }
}
