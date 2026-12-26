package dev.nthings.tessera.starlight;

import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.CssNumber;
import dev.nthings.tessera.css.FontStack;
import dev.nthings.tessera.css.Theme;
import dev.nthings.tessera.css.Tokens;

/// Starlight color, type, and spacing tokens mapped onto Tessera’s theme.
final class StarlightTheme {

  private StarlightTheme() {}

  static Theme theme() {
    return Theme.defaults()
        .with(
            Tokens.FONT_BODY,
            FontStack.of(
                FontStack.named("Segoe UI"),
                FontStack.Generic.SYSTEM_UI,
                FontStack.Generic.SANS_SERIF))
        .with(Tokens.LINE_HEIGHT_BODY, CssNumber.of(1.75))
        .with(Tokens.FONT_SIZE_2XL, CssLength.rem(2.25))
        .with(Tokens.FONT_SIZE_MD, CssLength.rem(1))
        .with(Tokens.RADIUS_MD, CssLength.rem(0.5))
        .with(Tokens.RADIUS_LG, CssLength.rem(0.5))
        .with(Tokens.SURFACE_CANVAS, hexLightDark(0xffffff, 0x17181c))
        .with(Tokens.SURFACE_CARD, hexLightDark(0xffffff, 0x23262f))
        .with(Tokens.SURFACE_SUBTLE, hexLightDark(0xf6f7f9, 0x23262f))
        .with(Tokens.TEXT_PRIMARY, hexLightDark(0x17181c, 0xedeef3))
        .with(Tokens.TEXT_MUTED, hexLightDark(0x353841, 0xc1c3c8))
        .with(Tokens.ACCENT_PRIMARY, hexLightDark(0x3d50f5, 0x7a9cff))
        .with(Tokens.ACCENT_TEXT, hexLightDark(0x3344d9, 0xb3c7ff))
        .with(Tokens.BORDER_SUBTLE, hexLightDark(0xc1c3c8, 0x353841))
        .with(Tokens.CONTROL_FG, Tokens.TEXT_PRIMARY);
  }

  static CssColor hexLightDark(int light, int dark) {
    return CssColor.lightDark(CssColor.srgb(light), CssColor.srgb(dark));
  }

  static CssColor canvas() {
    return Tokens.SURFACE_CANVAS;
  }

  static CssColor nav() {
    return hexLightDark(0xf6f7f9, 0x23262f);
  }

  static CssColor heading() {
    return Tokens.TEXT_PRIMARY;
  }

  static CssColor accentFill() {
    return hexLightDark(0x3d50f5, 0x3369ff);
  }
}
