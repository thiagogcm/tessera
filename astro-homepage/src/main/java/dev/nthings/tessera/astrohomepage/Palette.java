package dev.nthings.tessera.astrohomepage;

import dev.nthings.tessera.components.ComponentStyle;
import dev.nthings.tessera.components.ContentTabs;
import dev.nthings.tessera.css.Animatable;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssDuration;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Easing;
import dev.nthings.tessera.css.FontStack;
import dev.nthings.tessera.css.Media;
import dev.nthings.tessera.css.Overflow;
import dev.nthings.tessera.css.ScopeStyle;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.TextWrap;
import dev.nthings.tessera.css.Theme;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.Transition;
import dev.nthings.tessera.css.Typography;

/// Homepage fonts and the two tab treatments on the dark canvas.
final class Palette {
  private Palette() {}

  /// The bundled Obviously face varies only in weight. The responsive page stylesheet
  /// controls the measure and size of each heading at the page breakpoints.
  static void documentStyles(ScopeStyle document) {
    var display = Typography.of(FontStack.of(FontStack.named("Obviously"),
        FontStack.Generic.SYSTEM_UI, FontStack.Generic.SANS_SERIF))
        .weight(475).wrap(TextWrap.BALANCE);
    document
        .root(s -> s.css("scrollbar-gutter", "auto"))
        .select(".btn-primary, .btn-secondary", s -> s.transition(
            Transition.of(CssDuration.ms(500), Easing.easeInOut(), Animatable.COLOR,
                Animatable.BORDER_COLOR, Animatable.BACKGROUND_COLOR).whenMotionSafe()))
        .select(".hero h1", display.lineHeight(1.1))
        .select(".section h2", display.lineHeight(1.2))
        .select(".section.intro > h2", display.weight(290).lineHeight(1.12))
        .select(".intro h2 strong", s -> s.fontWeight(475));
  }

  /// Keep tab spacing and typography local. The panel contents inherit the site palette.
  private static void tabs(ComponentStyle<ContentTabs> scope) {
    var clear = CssColor.transparent();
    scope
        .root(s -> s.bg(clear).border(Border.none()))
        .part(ContentTabs.TAB_LIST, s -> s
            .token(Tokens.TEXT_MUTED, CssColor.srgb(0xbfc1c9))
            .gap(CssLength.rem(1)).overflowX(Overflow.AUTO).p(CssLength.rem(0.25))
            .border(Border.none()).bg(clear))
        .part(ContentTabs.UNDERLINE, s -> s.hidden())
        .part(ContentTabs.PANEL, s -> s.p(CssLength.zero()).pt(CssLength.rem(1.5)))
        .part(ContentTabs.TAB, s -> s
            .flexShrink(0).p(CssLength.zero()).fontWeight(400)
            .on(State.HOVER, h -> h.bg(clear).textColor(Tokens.TEXT_MUTED)))
        .part(ContentTabs.SELECTED_TAB, s -> s.fontWeight(400)
            .on(Media.FORCED_COLORS, forced -> forced.underline()));
  }

  static void frameworks(ComponentStyle<ContentTabs> scope) {
    tabs(scope);
    scope
        .part(ContentTabs.TAB_LIST, s -> s.css("flex-wrap", "nowrap")
            .px(CssLength.zero()).gap(CssLength.rem(1.5)))
        .part(ContentTabs.TAB, s -> s.flexCol().itemsCenter()
            .fontSize(CssLength.rem(1)).lineHeight(1.5)
            .gap(CssLength.rem(0.75)).inlineSize(CssLength.rem(4.5)))
        .on(HomePage.WIDTHS.only(HomePage.Width.PHONE), phone -> phone
            .part(ContentTabs.TAB_LIST, s -> s.gap(CssLength.rem(1)))
            .part(ContentTabs.TAB, s -> s.inlineSize(CssLength.rem(3.25))));
  }

  static void categories(ComponentStyle<ContentTabs> scope) {
    tabs(scope);
    var pill = CssColor.srgb(0xffffff, 0.05);
    var ink = CssColor.srgb(0x6021ab);
    scope
        .part(ContentTabs.TAB_LIST, s -> s.css("flex-wrap", "nowrap").px(CssLength.zero()))
        .part(ContentTabs.PANEL, s -> s.pt(CssLength.rem(2)))
        .part(ContentTabs.TAB, s -> s.fontSize(CssLength.rem(1)).lineHeight(1.5)
            .py(CssLength.rem(0.5)).px(CssLength.rem(1.5))
            .rounded(Tokens.RADIUS_FULL).bg(pill)
            .on(State.HOVER, h -> h.bg(pill)))
        .part(ContentTabs.SELECTED_TAB, s -> s
            .bg(CssColor.white()).textColor(ink)
            .on(State.HOVER, h -> h.bg(CssColor.white()).textColor(ink)));
  }

  static Theme theme() {
    return Theme.defaults()
        .with(Tokens.FONT_BODY, FontStack.of(FontStack.named("Inter"), FontStack.Generic.SYSTEM_UI))
        .with(
            Tokens.FONT_MONO,
            FontStack.of(FontStack.named("MDIO"), FontStack.Generic.UI_MONOSPACE));
  }
}
