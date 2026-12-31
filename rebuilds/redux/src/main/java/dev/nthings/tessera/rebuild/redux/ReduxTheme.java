package dev.nthings.tessera.rebuild.redux;

import module java.base;
import module dev.nthings.tessera.compiler;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

final class ReduxTheme {
  static final Typography TITLE = Typography.empty().size(rem(3)).lineHeight(1.25);
  static final Typography SECTION = TITLE.size(rem(2));
  static final Typography SUBSECTION = SECTION.size(rem(1.5));

  private ReduxTheme() {}

  static Theme theme() {
    var purple = CssColor.lightDark("#764abc", "#ba8fff");
    var purpleText = CssColor.lightDark("#5e3b96", "#d4b8ff");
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
        .with(Tokens.FONT_SIZE_MD, rem(1))
        .with(Tokens.LINE_HEIGHT_BODY, CssNumber.of(1.65))
        .with(Tokens.SURFACE_CANVAS, CssColor.lightDark("#ffffff", "#1b1b1d"))
        .with(Tokens.SURFACE_CARD, CssColor.lightDark("#ffffff", "#242526"))
        .with(Tokens.SURFACE_SUBTLE, CssColor.lightDark("#f5f6f7", "#303846"))
        .with(Tokens.TEXT_PRIMARY, CssColor.lightDark("#1c1e21", "#ffffff"))
        .with(Tokens.TEXT_MUTED, CssColor.lightDark("#525860", "#c4c9ce"))
        .with(Tokens.ACCENT_PRIMARY, purple)
        .with(Tokens.ACCENT_TEXT, purpleText)
        .with(Tokens.BORDER_SUBTLE, CssColor.lightDark("#dadde1", "#444950"))
        .with(Tokens.RADIUS_SM, rem(0.25))
        .with(Tokens.RADIUS_MD, px(4))
        .with(Tokens.RADIUS_LG, rem(0.4));
  }
}
