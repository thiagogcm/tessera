package dev.nthings.tessera.internal.components;

import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.Tone;
import dev.nthings.tessera.internal.css.Tint;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/// The tinted surfaces of the built-in components. Each constant is the only definition of its
/// recipe: a component paints with it, and `components.ThemeContrast` measures every tint in
/// [#ALL].
public final class Tints {
  /// Tinted badges, labelled in the tone's text color.
  public static final Tint BADGE =
      new Tint(
          "tinted badges",
          Tint.Blend.OVER,
          List.of(Tokens.SURFACE_CANVAS, Tokens.SURFACE_CARD),
          tonal(),
          List.of(Tone::textColor),
          14);

  /// Outline and ghost buttons on hover, labelled in the tone's text color.
  public static final Tint BUTTON_HOVER =
      new Tint(
          "outline and ghost buttons on hover",
          Tint.Blend.OVER,
          List.of(Tokens.SURFACE_CANVAS, Tokens.SURFACE_CARD),
          tonal(),
          List.of(Tone::textColor),
          12);

  /// The table of contents entry for the section in view, in the accent text color.
  public static final Tint CURRENT_ENTRY =
      new Tint(
          "the current table of contents entry",
          Tint.Blend.OVER,
          List.of(Tokens.SURFACE_CANVAS, Tokens.SURFACE_CARD),
          Set.of(Tone.ACCENT),
          List.of(Tone::textColor),
          24);

  /// Callout panels, in the control text color.
  public static final Tint CALLOUT =
      new Tint(
          "callouts",
          Tint.Blend.INTO,
          List.of(Tokens.SURFACE_CARD),
          tonal(),
          List.of(tone -> Tokens.CONTROL_FG),
          14);

  /// Inserted (success) and deleted (danger) code lines, in the tone's text color.
  public static final Tint CODE_CHANGE =
      new Tint(
          "changed code lines",
          Tint.Blend.OVER,
          List.of(Tokens.SURFACE_CARD),
          Set.of(Tone.SUCCESS, Tone.DANGER),
          List.of(Tone::textColor),
          16);

  /// Highlighted code lines behind inherited body text and its syntax colors.
  public static final Tint CODE_HIGHLIGHT =
      new Tint(
          "highlighted code lines",
          Tint.Blend.OVER,
          List.of(Tokens.SURFACE_CARD),
          Set.of(Tone.ACCENT),
          List.of(
              tone -> Tokens.TEXT_PRIMARY,
              tone -> Tokens.SYNTAX_COMMENT,
              tone -> Tokens.SYNTAX_KEYWORD,
              tone -> Tokens.SYNTAX_STRING,
              tone -> Tokens.SYNTAX_CONSTANT,
              tone -> Tokens.SYNTAX_TYPE,
              tone -> Tokens.SYNTAX_FUNCTION,
              tone -> Tokens.SYNTAX_PROPERTY,
              tone -> Tokens.SYNTAX_TAG,
              tone -> Tokens.SYNTAX_META),
          15);

  /// Form fields the user left invalid.
  public static final Tint INVALID_FIELD =
      new Tint(
          "invalid form fields",
          Tint.Blend.INTO,
          List.of(Tokens.SURFACE_CARD),
          Set.of(Tone.DANGER),
          List.of(tone -> Tokens.TEXT_PRIMARY),
          8);

  /// Highlight sections: body text, the description and the eyebrow.
  public static final Tint SECTION =
      new Tint(
          "highlight sections",
          Tint.Blend.INTO,
          List.of(Tokens.SURFACE_CARD),
          Set.of(Tone.ACCENT),
          List.of(
              tone -> Tokens.TEXT_PRIMARY,
              tone -> Tokens.TEXT_MUTED,
              tone -> Tokens.ACCENT_PRIMARY),
          6);

  /// Step numbers, shading toward the accent from the first step to the last.
  public static final Tint STEP =
      new Tint(
          "step numbers",
          Tint.Blend.INTO,
          List.of(Tokens.SURFACE_SUBTLE),
          Set.of(Tone.ACCENT),
          List.of(tone -> Tokens.TEXT_PRIMARY),
          20,
          60);

  /// Every tint the theme contrast check measures. A recipe is checked once it is listed here.
  public static final List<Tint> ALL =
      List.of(
          BADGE,
          BUTTON_HOVER,
          CURRENT_ENTRY,
          CALLOUT,
          CODE_CHANGE,
          CODE_HIGHLIGHT,
          INVALID_FIELD,
          SECTION,
          STEP);

  private Tints() {}

  /// Every tone but [Tone#NEUTRAL], whose components paint [Tokens#SURFACE_SUBTLE] instead.
  private static Set<Tone> tonal() {
    return EnumSet.complementOf(EnumSet.of(Tone.NEUTRAL));
  }
}
