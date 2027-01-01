package dev.nthings.tessera.rebuild.mealie;

import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.FontStack;
import dev.nthings.tessera.css.Theme;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.Typography;

/// Mealie colors and type. Brand orange is `#e58325`; accent tokens are darkened to WCAG AA.
final class MealieTheme {
  static final CssColor ORANGE = CssColor.srgb(0xe58325);
  static final CssColor ORANGE_DARK = CssColor.srgb(0x6b3a07);
  static final CssColor ORANGE_LIGHT = CssColor.srgb(0xffd0a0);
  static final CssColor WHITE = CssColor.white();
  static final CssColor BANNER = CssColor.srgb(0x000000, 0.87);
  static final CssColor CANVAS_LIGHT = CssColor.srgb(0xffffff);
  static final CssColor CANVAS_DARK = CssColor.srgb(0x1a1b1b);
  static final CssColor SUBTLE_LIGHT = CssColor.srgb(0xf7fafc);
  static final CssColor SUBTLE_DARK = CssColor.srgb(0x1f1e1e);
  static final CssColor TEXT_LIGHT = CssColor.srgb(0x000000, 0.87);
  static final CssColor TEXT_DARK = CssColor.srgb(0xe6e6e6);
  static final CssColor MUTED_LIGHT = CssColor.srgb(0x5f6368);
  static final CssColor MUTED_DARK = CssColor.srgb(0xb0b0b0);
  static final CssLength GRID = CssLength.px(1280);
  static final CssLength CONTENT = CssLength.px(1220);


  static final Typography DISPLAY =
      Typography.empty().size(CssLength.px(48)).weight(700).tracking(CssLength.em(-0.025)).lineHeight(1);
  static final Typography HEADING = Typography.empty().lineHeight(1.25).size(CssLength.px(30)).weight(600);
  static final Typography CARD_TITLE = HEADING.size(CssLength.px(18));
  static final Typography HIGHLIGHT = HEADING.size(CssLength.px(27)).lineHeight(1.25);
  static final Typography FEATURE_TITLE = HEADING.size(CssLength.px(17)).lineHeight(1.3);
  static final Typography BODY = Typography.of(Tokens.FONT_BODY).size(CssLength.px(16)).lineHeight(1.75);
  static final Typography ARTICLE = BODY.size(CssLength.px(15)).lineHeight(1.8);
  static final Typography CAPTION = BODY.size(CssLength.px(14)).lineHeight(1.7);
  static final Typography CHIP = Typography.empty().size(CssLength.px(14)).weight(500);

  private MealieTheme() {}

  static Theme theme() {
    return Theme.defaults()
        .with(
            Tokens.FONT_BODY,
            FontStack.of(
                FontStack.named("Roboto"),
                FontStack.Generic.SYSTEM_UI,
                FontStack.Generic.SANS_SERIF))
        .with(
            Tokens.FONT_MONO,
            FontStack.of(FontStack.named("Roboto Mono"), FontStack.Generic.UI_MONOSPACE))
        .with(Tokens.SURFACE_CANVAS, CssColor.lightDark(CANVAS_LIGHT, CANVAS_DARK))
        .with(Tokens.SURFACE_CARD, CssColor.lightDark(CANVAS_LIGHT, CssColor.srgb(0x242424)))
        .with(Tokens.SURFACE_SUBTLE, CssColor.lightDark(SUBTLE_LIGHT, SUBTLE_DARK))
        .with(Tokens.TEXT_PRIMARY, CssColor.lightDark(TEXT_LIGHT, TEXT_DARK))
        .with(Tokens.TEXT_MUTED, CssColor.lightDark(MUTED_LIGHT, MUTED_DARK))
        .with(Tokens.ACCENT_PRIMARY, CssColor.lightDark(ORANGE_DARK, ORANGE))
        .with(Tokens.ACCENT_TEXT, CssColor.lightDark(ORANGE_DARK, ORANGE_LIGHT))
        .with(Tokens.TEXT_PRIMARY, CssColor.lightDark(TEXT_LIGHT, CssColor.srgb(0xf5f5f5)))
        .with(
            Tokens.SYNTAX_COMMENT,
            CssColor.lightDark(CssColor.srgb(0x5f6368), CssColor.srgb(0xc5cdd6)))
        .with(
            Tokens.SYNTAX_KEYWORD,
            CssColor.lightDark(CssColor.srgb(0xb42318), CssColor.srgb(0xffb4ae)))
        .with(
            Tokens.BORDER_SUBTLE,
            CssColor.lightDark(CssColor.srgb(0x000000, 0.12), CssColor.srgb(0xffffff, 0.12)))
        .with(Tokens.RADIUS_SM, CssLength.px(4))
        .with(Tokens.FONT_SIZE_MD, CssLength.px(16));
  }
}
