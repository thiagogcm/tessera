package dev.nthings.tessera.components;

import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.Declarations;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.Tone;
import dev.nthings.tessera.internal.components.Tints;

/// Surface style shared by [Button] and [Badge], painted in the component's tone:
///
/// - `SOLID`: filled with the tone.
/// - `TINTED`: a light tint of the tone with tone text.
/// - `OUTLINE`: transparent with a tone border.
/// - `GHOST`: transparent with tone text and no border.
public enum Variant {
  SOLID,
  TINTED,
  OUTLINE,
  GHOST;

  /// Paints this surface in `tone` over a transparent border. The neutral tone uses primary text
  /// and a subtle border.
  void paint(Declarations style, Tone tone) {
    var neutral = tone == Tone.NEUTRAL;
    var fill = neutral ? Tokens.TEXT_PRIMARY : tone.color();
    var text = neutral ? Tokens.TEXT_PRIMARY : tone.textColor();
    style.border(Border.hairline(CssColor.transparent()));
    switch (this) {
      case SOLID -> style.bg(fill).textColor(tone.onSolid());
      case TINTED ->
          style
              .bg(neutral ? Tokens.SURFACE_SUBTLE : Tints.BADGE.fill(tone))
              .textColor(neutral ? text : Tints.BADGE.text(tone));
      case OUTLINE ->
          style
              .bg(CssColor.transparent())
              .textColor(text)
              .border(Border.hairline(neutral ? Tokens.BORDER_SUBTLE : fill));
      case GHOST -> style.bg(CssColor.transparent()).textColor(text);
    }
  }
}
