package dev.nthings.tessera.css;

import com.google.errorprone.annotations.CheckReturnValue;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.diagnostic.StyleRule;
import dev.nthings.tessera.internal.css.ContrastPair;
import dev.nthings.tessera.internal.css.CssAccess;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/// The values of the design tokens, emitted as custom properties on `:root` in `@layer theme`.
/// Immutable: start from [#defaults()] and override tokens with [#with(DesignToken, CssValue)],
/// which returns a new theme, then pass it to `Compiler.withTheme` or `BrowserRoot.mount`. Both
/// reject a theme whose text colors fall below WCAG AA contrast on the surfaces built-in components
/// draw them on, as `components.ThemeContrast` checks.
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

  private record Contrast(List<ContrastPair> pairs, List<Diagnostic> failures) {}

  static {
    CssAccess.register(new CssCollection());
  }

  private static final Theme DEFAULTS = defaultTheme();

  private final Map<String, Entry> entries;
  private final ColorScheme colorScheme;

  /// The last contrast check of this theme. A race computes the same immutable list twice at worst.
  private volatile @Nullable Contrast contrast;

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
    next.put(token.name(), new Entry(token, normalizeLayers(value)));
    return new Theme(next, colorScheme);
  }

  // Lift scheme choices out of image stacks once, preserving layer order in both branches.
  private static CssValue normalizeLayers(CssValue value) {
    if (value instanceof CssImage.Stack || value instanceof CssImage.LightDark) {
      var image = (CssImage) value;
      var light = resolveImage(image, false);
      var dark = resolveImage(image, true);
      return light.equals(dark) ? light : CssImage.lightDark(light, dark);
    }
    return value;
  }

  private static CssImage resolveImage(CssImage image, boolean dark) {
    return switch (image) {
      case CssImage.LightDark pair -> resolveImage(dark ? pair.dark() : pair.light(), dark);
      case CssImage.Stack stack ->
          new CssImage.Stack(
              stack.layers().stream().map(layer -> resolveImage(layer, dark)).toList());
      default -> image;
    };
  }

  /// The WCAG AA contrast failures of this theme over `pairs`, checked once: the theme is
  /// immutable, and one catalogue describes every pair the library draws.
  List<Diagnostic> contrast(List<ContrastPair> pairs) {
    var checked = contrast;
    if (checked == null || checked.pairs() != pairs) {
      checked = new Contrast(pairs, ContrastCheck.diagnostics(this, pairs));
      contrast = checked;
    }
    return checked.failures();
  }

  /// Emit the entire theme on one element, including aliases, density-dependent lengths, and the
  /// theme's color scheme so a nested theme resets an ancestor's scheme.
  void emitTokens(Declarations style) {
    style.use(this);
    style.colorScheme(colorScheme);
    entries.forEach((name, entry) -> {
      var property = CustomProperty.named(name);
      style.customProperty(property, resolveValue(entry.value()));
      if (colorScheme == ColorScheme.LIGHT_DARK && entry.value() instanceof SchemeValue pair) {
        style.darkProperty(property.toCss(), pair.darkValue().toCss());
      }
    });
  }

  /// The value this theme gives the token named `name`, or null if it does not define one.
  @Nullable CssValue value(String name) {
    var entry = entries.get(name);
    return entry == null ? null : entry.value();
  }

  /// The `--name:value` declarations, in theme order. Token names were validated when the tokens
  /// were constructed. Non-color light/dark pairs emit their active scheme branch (or their light
  /// branch when [#colorScheme()] is [ColorScheme#LIGHT_DARK], paired with [#darkDeclarations()]).
  List<String> declarations() {
    return entries.values().stream()
        .map(entry -> "--" + entry.token().name() + ":" + resolveValue(entry.value()).toCss())
        .toList();
  }

  /// Dark-mode overrides for non-color `lightDark(...)` tokens when [#colorScheme()] is
  /// [ColorScheme#LIGHT_DARK]. Empty when the theme has no such tokens or is locked to one scheme.
  List<String> darkDeclarations() {
    if (colorScheme != ColorScheme.LIGHT_DARK) {
      return List.of();
    }
    return entries.values().stream()
        .filter(entry -> entry.value() instanceof SchemeValue)
        .map(entry ->
            "--" + entry.token().name() + ":" + ((SchemeValue) entry.value()).darkValue().toCss())
        .toList();
  }

  private CssValue resolveValue(CssValue value) {
    if (value instanceof SchemeValue schemeValue) {
      return colorScheme == ColorScheme.DARK ? schemeValue.darkValue() : schemeValue.lightValue();
    }
    return value;
  }

  /// The root theme for inspection, before serializing the custom properties.
  StyleRule rule() {
    var values =
        entries.values().stream()
            .map(entry ->
                new StyleRule.Declaration(
                    "--" + entry.token().name(),
                    resolveValue(entry.value()).toCss(),
                    null,
                    List.of()))
            .toList();
    return new StyleRule(List.of(), values, null);
  }

  @Override
  public boolean equals(@Nullable Object other) {
    return other instanceof Theme theme
        && theme.colorScheme == colorScheme
        && theme.declarations().equals(declarations())
        && theme.darkDeclarations().equals(darkDeclarations());
  }

  @Override
  public int hashCode() {
    return 31 * (31 * colorScheme.hashCode() + declarations().hashCode())
        + darkDeclarations().hashCode();
  }

  @Override
  public String toString() {
    var body = String.join(";", declarations());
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
