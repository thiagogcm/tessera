package dev.nthings.tessera.rebuild.redux;

import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.FontStack;
import dev.nthings.tessera.css.Theme;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.Typography;

final class ReduxTheme {
  static final Typography TITLE = Typography.empty().size(CssLength.rem(3)).lineHeight(1.25);
  static final Typography SECTION = TITLE.size(CssLength.rem(2));
  static final Typography SUBSECTION = SECTION.size(CssLength.rem(1.5));

  private ReduxTheme() {}

  static CssColor hex(String value) {
    return CssColor.parseHex(value).orElseThrow();
  }

  static Theme theme() {
    var purple = CssColor.lightDark(hex("#764abc"), hex("#ba8fff"));
    var purpleText = CssColor.lightDark(hex("#5e3b96"), hex("#d4b8ff"));
    return Theme.defaults()
        .with(
            Tokens.FONT_BODY,
            FontStack.of(
                FontStack.Generic.SYSTEM_UI,
                FontStack.named("Segoe UI"),
                FontStack.named("Roboto"),
                FontStack.Generic.SANS_SERIF))
        .with(
            Tokens.FONT_MONO,
            FontStack.of(
                FontStack.named("SFMono-Regular"),
                FontStack.named("Menlo"),
                FontStack.named("Consolas"),
                FontStack.Generic.MONOSPACE))
        .with(Tokens.FONT_SIZE_MD, CssLength.rem(1))
        .with(Tokens.LINE_HEIGHT_BODY, dev.nthings.tessera.css.CssNumber.of(1.65))
        .with(Tokens.SURFACE_CANVAS, CssColor.lightDark(hex("#ffffff"), hex("#1b1b1d")))
        .with(Tokens.SURFACE_CARD, CssColor.lightDark(hex("#ffffff"), hex("#242526")))
        .with(Tokens.SURFACE_SUBTLE, CssColor.lightDark(hex("#f5f6f7"), hex("#303846")))
        .with(Tokens.TEXT_PRIMARY, CssColor.lightDark(hex("#1c1e21"), hex("#ffffff")))
        .with(Tokens.TEXT_MUTED, CssColor.lightDark(hex("#525860"), hex("#c4c9ce")))
        .with(Tokens.ACCENT_PRIMARY, purple)
        .with(Tokens.ACCENT_TEXT, purpleText)
        .with(Tokens.BORDER_SUBTLE, CssColor.lightDark(hex("#dadde1"), hex("#444950")))
        .with(Tokens.RADIUS_SM, CssLength.rem(0.25))
        .with(Tokens.RADIUS_MD, CssLength.px(4))
        .with(Tokens.RADIUS_LG, CssLength.rem(0.4));
  }
}
