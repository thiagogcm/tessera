package dev.nthings.tessera.internal.css;

import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.Tone;
import dev.nthings.tessera.internal.css.ContrastPair.Ink;
import dev.nthings.tessera.internal.css.ContrastPair.Surface;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/// Every pair of text and surface colors the library draws from the tokens of a theme, which
/// `Theme.contrastFailures` measures.
public final class ContrastPairs {

  public static final List<ContrastPair> ALL = catalog();

  private ContrastPairs() {}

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
    add(pairs, Ink.of(Tokens.ACCENT_TEXT), canvas, "active navigation tabs and section eyebrows");
    add(pairs, Ink.of(Tokens.ACCENT_TEXT), card, "active content tabs and pager links");
    add(pairs, Ink.of(Tokens.ACCENT_TEXT), subtle, "hovered pager links");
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
