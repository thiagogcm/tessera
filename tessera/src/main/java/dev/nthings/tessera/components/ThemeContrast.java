package dev.nthings.tessera.components;

import dev.nthings.tessera.css.Theme;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.Tone;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.internal.components.Tints;
import dev.nthings.tessera.internal.css.ContrastPair;
import dev.nthings.tessera.internal.css.ContrastPair.Ink;
import dev.nthings.tessera.internal.css.ContrastPair.Surface;
import dev.nthings.tessera.internal.css.CssAccess;
import dev.nthings.tessera.internal.css.Tint;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/// The WCAG AA contrast check of a [Theme], over the text and surface pairs the built-in components
/// draw from its tokens. Each backend rejects a theme that fails it.
public final class ThemeContrast {

  private static final List<ContrastPair> PAIRS = catalog();

  private ThemeContrast() {}

  /// The contrast failures of `theme` as `theme-contrast` diagnostics, empty when it passes. Checks
  /// every text and surface pair that built-in components draw from color tokens, such as
  /// [Tokens#TEXT_MUTED] on [Tokens#SURFACE_SUBTLE] or a [Tone]'s label on its solid fill, against
  /// 4.5:1 in both the light and the dark color scheme. Token aliases, `light-dark()`, `sameHue`,
  /// `color-mix()` and `contrast-color()` resolve statically; a pair is skipped when a color
  /// depends on the page, such as `currentColor`, a token the theme does not define, or a cycle of
  /// token aliases. Checking the same theme again returns the same list.
  public static List<Diagnostic> check(Theme theme) {
    return CssAccess.get().contrast(theme, PAIRS);
  }

  /// Token text on token surfaces, each tone's label on its solid fill, and every text of every
  /// tint.
  private static List<ContrastPair> catalog() {
    var canvas = Surface.of(Tokens.SURFACE_CANVAS);
    var card = Surface.of(Tokens.SURFACE_CARD);
    var subtle = Surface.of(Tokens.SURFACE_SUBTLE);
    var pairs = new LinkedHashMap<List<Object>, ContrastPair>();

    add(pairs, Ink.of(Tokens.TEXT_PRIMARY), canvas, "body text");
    add(pairs, Ink.of(Tokens.TEXT_PRIMARY), card, "cards, dialogs, menus and form controls");
    add(pairs, Ink.of(Tokens.TEXT_PRIMARY), subtle, "hovered menu items and search results");
    add(pairs, Ink.of(Tokens.TEXT_MUTED), canvas, "secondary text, hints and breadcrumbs");
    add(pairs, Ink.of(Tokens.TEXT_MUTED), card, "card and dialog descriptions");
    add(pairs, Ink.of(Tokens.TEXT_MUTED), subtle, "table headers and code captions");
    add(pairs, Ink.of(Tokens.CONTROL_FG), canvas, "field and switch labels");
    add(pairs, Ink.of(Tokens.CONTROL_FG), card, "field labels inside cards");
    add(
        pairs,
        Ink.of(Tokens.ACCENT_PRIMARY),
        canvas,
        "active navigation tabs and section eyebrows");
    add(pairs, Ink.of(Tokens.ACCENT_PRIMARY), card, "active content tabs and pager links");
    add(pairs, Ink.of(Tokens.ACCENT_PRIMARY), subtle, "hovered pager links");
    for (var text : Tints.CODE_HIGHLIGHT.texts(Tone.ACCENT)) {
      add(pairs, Ink.of(text), card, "highlighted code");
    }

    add(
        pairs,
        Ink.of(Tokens.SURFACE_CARD),
        Surface.of(Tokens.TEXT_PRIMARY),
        "solid neutral buttons and badges");

    for (var tone : Tone.values()) {
      if (tone == Tone.NEUTRAL) {
        continue;
      }
      var name = tone.name().toLowerCase(Locale.ROOT);
      var text = Ink.of(tone.textColor());
      add(pairs, text, canvas, name + " outline badges, outline and ghost buttons, and messages");
      add(pairs, text, card, name + " outline badges, buttons and messages inside cards");
      add(
          pairs,
          new Ink(tone.onSolid(), "the solid " + name + " label color"),
          Surface.of(tone.color()),
          name + " solid buttons and badges");
    }

    Tint.HIGHLIGHT.pairs().forEach(pair -> add(pairs, pair));
    for (var tint : Tints.ALL) {
      tint.pairs().forEach(pair -> add(pairs, pair));
    }
    return List.copyOf(pairs.values());
  }

  private static void add(
      Map<List<Object>, ContrastPair> pairs, Ink ink, Surface surface, String use) {
    add(pairs, new ContrastPair(ink, surface, use));
  }

  /// Records a pair, merging its use into that of an equal pair already present.
  private static void add(Map<List<Object>, ContrastPair> pairs, ContrastPair pair) {
    pairs.merge(
        List.of(pair.ink().color(), pair.surface().layers()),
        pair,
        (first, second) ->
            new ContrastPair(first.ink(), first.surface(), first.use() + "; " + second.use()));
  }
}
