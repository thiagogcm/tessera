package dev.nthings.tessera.css;

import dev.nthings.tessera.core.Diagnostic;
import dev.nthings.tessera.core.Location;
import dev.nthings.tessera.internal.css.Tint;
import dev.nthings.tessera.internal.foundation.Decimals;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/// The text and surface color pairs built-in components draw from theme tokens, and the WCAG AA
/// check of each pair in both color schemes. Backs [Theme#contrastDiagnostics()]. Tinted surfaces
/// come from [Tint], the recipes the components paint with.
final class ThemeContrast {

  static final String RULE = "theme-contrast";

  /// WCAG 2.2 success criterion 1.4.3 (AA) minimum for text below the large-text size. Every pair
  /// is text at component sizes; non-text indicators such as focus rings and switch tracks use
  /// [Tokens#ACCENT_PRIMARY], which its text pairs already hold to this stricter minimum.
  static final double TEXT_MINIMUM = 4.5;

  private static final List<Pair> PAIRS = catalog();

  private ThemeContrast() {}

  /// The color scheme a `light-dark()` value follows, and the opaque user-agent canvas a
  /// translucent page background shows through.
  enum Scheme {
    LIGHT(ColorMath.WHITE),
    DARK(ColorMath.srgb(0x121212, 1));

    private final ColorMath.Lab canvas;

    Scheme(ColorMath.Lab canvas) {
      this.canvas = canvas;
    }

    /// `light` or `dark`, as messages name the scheme.
    String label() {
      return name().toLowerCase(Locale.ROOT);
    }
  }

  /// A text color. An author fixes a token by overriding it; any other color is a component
  /// constant, such as a solid fill's label color.
  private record Ink(CssColor color, String label) {}

  /// The layers beneath the text, painted upward from the page canvas. An author fixes a surface
  /// whose top layer is a token by overriding it; the fix of a tint is its text color.
  private record Surface(List<CssColor> layers, String label) {}

  private record Pair(Ink ink, Surface surface, String use) {}

  /// One pair evaluated in one scheme, when every color in it resolves statically.
  record Measurement(ColorMath.Lab text, ColorMath.Lab surface, double ratio) {}

  /// Every failing pair of `theme`, light scheme first, in catalog order.
  static List<Diagnostic> diagnostics(Theme theme) {
    var diagnostics = new ArrayList<Diagnostic>();
    for (var scheme : Scheme.values()) {
      var colors = new Colors(theme, scheme);
      for (var pair : PAIRS) {
        var measured = colors.measure(pair.ink().color(), pair.surface().layers());
        if (measured != null && measured.ratio() < TEXT_MINIMUM) {
          diagnostics.add(diagnostic(theme, scheme, pair, measured));
        }
      }
    }
    return List.copyOf(diagnostics);
  }

  /// `text` over `layers` (painted upward over the scheme's canvas) in `scheme`, or null if any
  /// color depends on runtime state such as `currentColor`, an undefined token, or a token cycle.
  static @Nullable Measurement measure(
      Theme theme, Scheme scheme, CssColor text, List<CssColor> layers) {
    return new Colors(theme, scheme).measure(text, layers);
  }

  /// The colors of one theme in one scheme. Each token resolves once, however many pairs use it.
  private static final class Colors {
    private final Theme theme;
    private final Scheme scheme;
    private final Map<String, ColorMath.@Nullable Lab> tokens = new HashMap<>();

    Colors(Theme theme, Scheme scheme) {
      this.theme = theme;
      this.scheme = scheme;
    }

    @Nullable Measurement measure(CssColor text, List<CssColor> layers) {
      var surface = scheme.canvas;
      for (var layer : layers) {
        var painted = resolve(layer);
        if (painted == null) {
          return null;
        }
        surface = ColorMath.over(painted, surface);
      }
      var ink = resolve(text);
      if (ink == null) {
        return null;
      }
      var visible = ColorMath.over(ink, surface);
      return new Measurement(visible, surface, ColorMath.contrast(visible, surface));
    }

    /// `color` as the theme computes it in the scheme, or null if it cannot be known statically.
    private ColorMath.@Nullable Lab resolve(CssColor color) {
      return switch (color) {
        case CssColors.Oklch oklch ->
            ColorMath.oklch(oklch.lightness(), oklch.chroma(), oklch.hue(), oklch.alpha());
        case CssColors.Srgb srgb -> ColorMath.srgb(srgb.rgb(), srgb.alpha());
        case CssColors.Named named ->
            named == CssColors.Named.TRANSPARENT ? ColorMath.TRANSPARENT : null;
        case CssColors.LightDark lightDark ->
            resolve(scheme == Scheme.LIGHT ? lightDark.light() : lightDark.dark());
        case CssColors.Relative relative -> {
          var origin = resolve(relative.base());
          yield origin == null
              ? null
              : ColorMath.oklch(
                  relative.lightness(), relative.chroma(), origin.hue(), origin.alpha());
        }
        case CssColors.Mix mix -> {
          var share = share(mix.weight());
          var one = resolve(mix.first());
          var two = resolve(mix.second());
          yield share == null || one == null || two == null
              ? null
              : ColorMath.mix(mix.space(), one, share, two);
        }
        case CssColors.ContrastOn contrastOn -> {
          var behind = resolve(contrastOn.background());
          if (behind == null || !behind.opaque()) {
            yield null;
          }
          yield ColorMath.contrast(ColorMath.WHITE, behind)
                  >= ColorMath.contrast(ColorMath.BLACK, behind)
              ? ColorMath.WHITE
              : ColorMath.BLACK;
        }
        case DesignToken.Color token -> token(token.name());
      };
    }

    /// A token's color, resolved once. A token on an alias cycle is null, as CSS makes it invalid,
    /// and so is every token that depends on one: a token reads as null while it resolves.
    private ColorMath.@Nullable Lab token(String name) {
      if (!tokens.containsKey(name)) {
        tokens.put(name, null);
        tokens.put(name, theme.value(name) instanceof CssColor value ? resolve(value) : null);
      }
      return tokens.get(name);
    }
  }

  /// A `color-mix()` weight as a share in `[0, 1]`, or null unless it is a plain percentage.
  private static @Nullable Double share(CssLength weight) {
    return weight instanceof CssPercentage percentage
            && percentage.value() >= 0
            && percentage.value() <= 100
        ? percentage.value() / 100
        : null;
  }

  private static Diagnostic diagnostic(
      Theme theme, Scheme scheme, Pair pair, Measurement measured) {
    var message =
        describe(pair.ink().color(), pair.ink().label(), theme)
            + " ("
            + hex(measured.text())
            + ") on "
            + describe(pair.surface().layers().getLast(), pair.surface().label(), theme)
            + " ("
            + hex(measured.surface())
            + ") has a contrast ratio of "
            + ratio(measured.ratio())
            + ":1 in the "
            + scheme.label()
            + " scheme, below the WCAG AA minimum of "
            + Decimals.format(TEXT_MINIMUM)
            + ":1 for text in "
            + pair.use();
    return new Diagnostic(RULE, message, fix(theme, scheme, pair, measured), Location.ROOT);
  }

  private static String fix(Theme theme, Scheme scheme, Pair pair, Measurement measured) {
    var textLighter =
        ColorMath.luminance(measured.text()) >= ColorMath.luminance(measured.surface());
    var changes = new ArrayList<String>();
    var flat = false;
    if (pair.ink().color() instanceof DesignToken.Color ink) {
      changes.add((textLighter ? "lighten " : "darken ") + name(ink));
      flat = !(theme.value(ink.name()) instanceof CssColors.LightDark);
    }
    if (pair.surface().layers().getLast() instanceof DesignToken.Color surface) {
      changes.add((textLighter ? "darken " : "lighten ") + name(surface));
      flat |= !(theme.value(surface.name()) instanceof CssColors.LightDark);
    }
    var advice =
        "To reach "
            + Decimals.format(TEXT_MINIMUM)
            + ":1 in the "
            + scheme.label()
            + " scheme, "
            + String.join(" or ", changes)
            + ".";
    return flat
        ? advice
            + " Use CssColor.lightDark(light, dark) to give a token separate light and dark values."
        : advice;
  }

  /// `label`, followed by the tokens `color` aliases in `theme`, if it is a token.
  private static String describe(CssColor color, String label, Theme theme) {
    var described = new StringBuilder(label);
    var seen = new HashSet<CssColor>();
    while (color instanceof DesignToken.Color token
        && seen.add(token)
        && theme.value(token.name()) instanceof DesignToken.Color alias) {
      described.append(" = ").append(name(alias));
      color = alias;
    }
    return described.toString();
  }

  private static String name(DesignToken.Color token) {
    return "--" + token.name();
  }

  /// `#rrggbb` of an opaque measured color.
  static String hex(ColorMath.Lab color) {
    return ColorMath.toSrgb(color).toCss();
  }

  /// `ratio` truncated to two decimals, so a failing ratio never prints as the minimum.
  private static String ratio(double ratio) {
    return BigDecimal.valueOf(ratio).setScale(2, RoundingMode.FLOOR).toPlainString();
  }

  /// The pairs built-in components draw: token text on token surfaces, each tone's label on its
  /// solid fill, and every text of every [Tint].
  private static List<Pair> catalog() {
    var canvas = on(Tokens.SURFACE_CANVAS);
    var card = on(Tokens.SURFACE_CARD);
    var subtle = on(Tokens.SURFACE_SUBTLE);
    var pairs = new LinkedHashMap<List<Object>, Pair>();

    add(pairs, ink(Tokens.TEXT_PRIMARY), canvas, "body text");
    add(pairs, ink(Tokens.TEXT_PRIMARY), card, "cards, dialogs, menus and form controls");
    add(pairs, ink(Tokens.TEXT_PRIMARY), subtle, "hovered menu items and search results");
    add(pairs, ink(Tokens.TEXT_MUTED), canvas, "secondary text, hints and breadcrumbs");
    add(pairs, ink(Tokens.TEXT_MUTED), card, "card and dialog descriptions");
    add(pairs, ink(Tokens.TEXT_MUTED), subtle, "table headers, code captions and neutral badges");
    add(pairs, ink(Tokens.CONTROL_FG), canvas, "field and switch labels");
    add(pairs, ink(Tokens.CONTROL_FG), card, "field labels inside cards");
    add(pairs, ink(Tokens.ACCENT_PRIMARY), canvas, "active navigation tabs and section eyebrows");
    add(pairs, ink(Tokens.ACCENT_PRIMARY), card, "active content tabs and pager links");
    add(pairs, ink(Tokens.ACCENT_PRIMARY), subtle, "hovered pager links");
    for (var text : Tint.CODE_HIGHLIGHT.texts(Tone.ACCENT)) {
      add(pairs, ink(text), card, "highlighted code");
    }

    // Solid neutral buttons fill with primary text; solid neutral badges with muted text.
    add(pairs, ink(Tokens.SURFACE_CARD), on(Tokens.TEXT_PRIMARY), "solid neutral buttons");
    add(pairs, ink(Tokens.SURFACE_CARD), on(Tokens.TEXT_MUTED), "solid neutral badges");

    for (var tone : Tone.values()) {
      if (tone == Tone.NEUTRAL) {
        continue;
      }
      var name = tone.name().toLowerCase(Locale.ROOT);
      var text = ink(tone.textColor());
      add(pairs, text, canvas, name + " outline badges, outline and ghost buttons, and messages");
      add(pairs, text, card, name + " outline badges, buttons and messages inside cards");
      add(
          pairs,
          new Ink(tone.onSolid(), "the solid " + name + " label color"),
          on(tone.color()),
          name + " solid buttons and badges");
    }

    for (var tint : Tint.values()) {
      for (var tone : tint.tones()) {
        for (var surface : surfaces(tint, tone)) {
          for (var text : tint.texts(tone)) {
            add(pairs, ink(text), surface, tint.use(tone));
          }
        }
      }
    }
    return List.copyOf(pairs.values());
  }

  /// Records a pair, merging the uses of a pair already present.
  private static void add(Map<List<Object>, Pair> pairs, Ink ink, Surface surface, String use) {
    pairs.merge(
        List.of(ink.color(), surface.layers()),
        new Pair(ink, surface, use),
        (first, second) -> new Pair(first.ink(), first.surface(), first.use() + "; " + use));
  }

  private static Ink ink(DesignToken.Color token) {
    return new Ink(token, name(token));
  }

  /// An opaque surface token over the page canvas.
  private static Surface on(DesignToken.Color token) {
    var layers =
        token.equals(Tokens.SURFACE_CANVAS)
            ? List.<CssColor>of(token)
            : List.<CssColor>of(Tokens.SURFACE_CANVAS, token);
    return new Surface(layers, name(token));
  }

  /// `tint` in `tone` over each surface it can sit on, at each percentage it paints.
  private static List<Surface> surfaces(Tint tint, Tone tone) {
    var surfaces = new ArrayList<Surface>();
    var source = name(tone.color()) + " ";
    for (var sample : tint.samples(tone)) {
      for (var base : tint.surfaces()) {
        var layers = new ArrayList<CssColor>();
        String label;
        if (tint.blend() == Tint.Blend.OVER) {
          layers.addAll(on(base).layers());
          label = source + "at " + sample.percent() + "% over " + name(base);
        } else {
          layers.add(Tokens.SURFACE_CANVAS);
          label = source + "mixed " + sample.percent() + "% into " + name(base);
        }
        layers.add(sample.fill());
        surfaces.add(new Surface(List.copyOf(layers), label));
      }
    }
    return surfaces;
  }
}
