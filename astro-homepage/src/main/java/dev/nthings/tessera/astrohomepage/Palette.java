package dev.nthings.tessera.astrohomepage;

import dev.nthings.tessera.css.FontStack;
import dev.nthings.tessera.css.Theme;
import dev.nthings.tessera.css.Tokens;

/// Homepage type. Color tokens stay at Tessera defaults so contrast checks pass; page CSS paints
/// the Astro dark palette.
final class Palette {
  private Palette() {}

  static Theme theme() {
    return Theme.defaults()
        .with(Tokens.FONT_BODY, FontStack.of(FontStack.named("Inter"), FontStack.Generic.SYSTEM_UI))
        .with(
            Tokens.FONT_MONO,
            FontStack.of(FontStack.named("MDIO"), FontStack.Generic.UI_MONOSPACE));
  }
}
