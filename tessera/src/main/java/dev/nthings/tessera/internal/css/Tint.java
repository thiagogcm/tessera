package dev.nthings.tessera.internal.css;

import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.CssNumber;
import dev.nthings.tessera.css.DesignToken;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.Tone;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;

/// The recipe of a tinted surface painted behind text from a [Tone]'s color, with the text colors
/// drawn on it. Whoever owns the surface declares the recipe once, paints with [#fill(Tone)] (a
/// ramp with [#ramp(Tone, CssNumber, CssNumber)]) and [#text(Tone)], and hands [#pairs()] to the
/// theme contrast check, so nothing is painted that the check does not measure.
public final class Tint {
  /// `highlight(Tone)` behind inherited body text.
  public static final Tint HIGHLIGHT =
      new Tint(
          "text highlights",
          Blend.OVER,
          List.of(Tokens.SURFACE_CANVAS, Tokens.SURFACE_CARD),
          EnumSet.allOf(Tone.class),
          List.of(tone -> Tokens.TEXT_PRIMARY),
          24);

  /// How a tint combines the tone's color with its surfaces.
  public enum Blend {
    /// The tone's color at the tint's opacity, over whichever surface is beneath.
    OVER,
    /// The tone's color mixed in OKLab into the surface, an opaque surface of its own.
    INTO
  }

  private final String use;
  private final Blend blend;
  private final List<DesignToken.Color> surfaces;
  private final List<Tone> tones;
  private final List<Function<Tone, DesignToken.Color>> texts;

  /// The tone's share: one percentage, or the first and the last of a ramp.
  private final List<Integer> percents;

  /// A recipe named for the components that paint it, `use`, such as `tinted badges`. It mixes the
  /// color of any of `tones` at `percents`, one percentage or the two ends of a ramp, and carries
  /// `texts`, the first of which is the color the components set. `surfaces` are the opaque
  /// surfaces the tint can sit on, or for [Blend#INTO] the one it is mixed into.
  public Tint(
      String use,
      Blend blend,
      List<DesignToken.Color> surfaces,
      Set<Tone> tones,
      List<Function<Tone, DesignToken.Color>> texts,
      Integer... percents) {
    this.use = use;
    this.blend = blend;
    this.surfaces = surfaces;
    this.tones = tones.stream().sorted().toList();
    this.texts = texts;
    this.percents = List.of(percents);
  }

  /// The background of this tint in `tone`. Throws IllegalArgumentException for a tone the tint
  /// does not declare, so a component cannot paint a pair the contrast check does not measure, and
  /// IllegalStateException for a ramp.
  public CssColor fill(Tone tone) {
    if (percents.size() > 1) {
      throw new IllegalStateException("The tint of " + use + " is a ramp; paint it with ramp()");
    }
    return paint(tone, CssLength.pct(percents.getFirst()));
  }

  /// The background of this ramp in `tone` at step `index` of `count`, which shades from the first
  /// percentage toward the last and reaches it at the last step. Throws as [#fill(Tone)] does for
  /// an undeclared tone.
  public CssColor ramp(Tone tone, CssNumber index, CssNumber count) {
    int first = percents.getFirst();
    var shading = CssLength.pct(percents.getLast() - first).times(index).dividedBy(count);
    return paint(tone, CssLength.pct(first).plus(shading));
  }

  /// Every text of this tint over every surface it can sit on, in each tone it paints and at each
  /// end of a ramp.
  public List<ContrastPair> pairs() {
    var pairs = new ArrayList<ContrastPair>();
    for (var tone : tones) {
      for (var percent : percents) {
        for (var base : surfaces) {
          var surface = surface(tone, percent, base);
          texts(tone)
              .forEach(text ->
                  pairs.add(new ContrastPair(ContrastPair.Ink.of(text), surface, use(tone))));
        }
      }
    }
    return pairs;
  }

  private ContrastPair.Surface surface(Tone tone, int percent, DesignToken.Color base) {
    var source = "--" + tone.color().name() + " ";
    var fill = paint(tone, CssLength.pct(percent));
    return switch (blend) {
      case OVER ->
          ContrastPair.Surface.of(base)
              .under(fill, source + "at " + percent + "% over --" + base.name());
      case INTO ->
          ContrastPair.Surface.of(Tokens.SURFACE_CANVAS)
              .under(fill, source + "mixed " + percent + "% into --" + base.name());
    };
  }

  private CssColor paint(Tone tone, CssLength weight) {
    requireTone(tone);
    var color = tone.color();
    return switch (blend) {
      case OVER -> color.mix(CssColor.Space.OKLCH, weight, CssColor.transparent());
      case INTO -> color.mix(CssColor.Space.OKLAB, weight, surfaces.getFirst());
    };
  }

  /// The text color components set on this tint in `tone`: the first of [#texts(Tone)].
  public DesignToken.Color text(Tone tone) {
    requireTone(tone);
    return texts.getFirst().apply(tone);
  }

  /// Every text color drawn on this tint in `tone`, including text that inherits its color.
  public List<DesignToken.Color> texts(Tone tone) {
    requireTone(tone);
    return texts.stream().map(text -> text.apply(tone)).toList();
  }

  /// The tones this tint paints, in [Tone] order.
  public List<Tone> tones() {
    return tones;
  }

  /// The components that paint this tint in `tone`, such as `info tinted badges`. A tint with one
  /// tone omits it.
  public String use(Tone tone) {
    return tones.size() == 1 ? use : tone.name().toLowerCase(Locale.ROOT) + " " + use;
  }

  private void requireTone(Tone tone) {
    if (!tones.contains(tone)) {
      throw new IllegalArgumentException(
          "The tint of " + use + " does not paint the " + tone + " tone");
    }
  }
}
