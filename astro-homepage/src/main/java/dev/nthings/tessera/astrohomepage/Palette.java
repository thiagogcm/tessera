package dev.nthings.tessera.astrohomepage;

import dev.nthings.tessera.components.ComponentStyle;
import dev.nthings.tessera.components.ContentTabs;
import dev.nthings.tessera.components.Dropdown;
import dev.nthings.tessera.components.Size;
import dev.nthings.tessera.components.StyleRecipe;
import dev.nthings.tessera.css.Animatable;
import dev.nthings.tessera.css.Animation;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.ColorScheme;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssDuration;
import dev.nthings.tessera.css.CssFilter;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Cursor;
import dev.nthings.tessera.css.Easing;
import dev.nthings.tessera.css.FontStack;
import dev.nthings.tessera.css.Keyframes;
import dev.nthings.tessera.css.Media;
import dev.nthings.tessera.css.Overflow;
import dev.nthings.tessera.css.ScopeStyle;
import dev.nthings.tessera.css.ScrollbarGutter;
import dev.nthings.tessera.css.Shadow;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.TextWrap;
import dev.nthings.tessera.css.Theme;
import dev.nthings.tessera.css.TimelineAxis;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.Transform;
import dev.nthings.tessera.css.Transition;
import dev.nthings.tessera.css.Typography;
import dev.nthings.tessera.css.WhiteSpace;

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
        .root(s -> s.scrollbarGutter(ScrollbarGutter.AUTO))
        .select(".btn-primary, .btn-secondary", s -> s.transition(
            Transition.of(CssDuration.ms(500), Easing.easeInOut(), Animatable.COLOR,
                Animatable.BORDER_COLOR, Animatable.BACKGROUND_COLOR)))
        .select(".feature-card:has(h3 a:focus-visible), .theme-card:focus-visible",
            card -> card.focusRing(CssColor.white()))
        .select(".feature-card:has(h3 a:focus-visible) h3 a:focus-visible",
            link -> link.outline(Border.none()))
        .select(".feature-card", s -> s.transition(
            Transition.of(CssDuration.ms(180), Easing.ease(), Animatable.BORDER_COLOR),
            Transition.of(CssDuration.ms(220), Easing.easeOut(), Animatable.TRANSFORM).whenMotionSafe())
            .on(State.anyOf(State.HOVER, State.FOCUS_WITHIN), active -> active
                .borderColor(CssColor.srgb(0x858b98, 0.4))
                .on(Media.MOTION_SAFE, safe -> safe.transform(Transform.translateY(CssLength.px(-2))))))
        .select(".hero h1", display.lineHeight(1.1))
        .select(".section h2", display.lineHeight(1.2))
        .select(".section.intro > h2", display.weight(290).lineHeight(1.12))
        .select(".intro h2 strong", s -> s.fontWeight(475));
  }

  private static final CssColor MUTED = CssColor.srgb(0xbfc1c9);

  static void menu(ComponentStyle<Dropdown> scope) {
    scope.part(Dropdown.TRIGGER, trigger -> trigger
        .inlineFlex().itemsCenter().gap(CssLength.rem(0.5))
        .bg(CssColor.transparent()).border(Border.none()).p(CssLength.zero())
        .fontInherit().textColor(MUTED).cursor(Cursor.POINTER)
        .on(State.anyOf(State.HOVER, State.FOCUS_VISIBLE), hover -> hover.textColor(CssColor.white()))
        .on(State.FOCUS_VISIBLE, focus -> focus.focusRing(CssColor.white())))
        .part(Dropdown.PANEL, panel -> panel
            .bg(CssColor.srgb(0x17142a)).p(CssLength.rem(0.5))
            .border(Border.hairline(CssColor.srgb(0xffffff, 0.16)))
            .mt(CssLength.rem(0.75)).minInlineSize(CssLength.rem(13))
            .rounded(CssLength.rem(0.75)))
        .part(Dropdown.ITEM, item -> item.block().textDecorationNone().textColor(MUTED)
            .px(CssLength.rem(1)).py(CssLength.rem(0.625)).rounded(CssLength.rem(0.5))
            .on(State.anyOf(State.HOVER, State.FOCUS_VISIBLE),
                h -> h.textColor(CssColor.white()).bg(CssColor.srgb(0xffffff, 0.08)))
            .on(State.FOCUS_VISIBLE, focus -> focus.focusRing(CssColor.white())));
  }

  enum Treatment { LOGOS, PILLS }

  static final StyleRecipe<ComponentStyle.Block<ContentTabs>, Treatment, Size> TABS =
      StyleRecipe.component(ContentTabs.class, Treatment.LOGOS, Size.MD, Palette::tabs)
          .variant(Treatment.LOGOS, Palette::frameworks)
          .variant(Treatment.PILLS, Palette::categories)
          .size(Size.MD, ContentTabs.PANEL.styles(s -> s.pt(CssLength.rem(1.5))))
          .size(Size.LG, ContentTabs.PANEL.styles(s -> s.pt(CssLength.rem(2))))
          .combination(Treatment.PILLS, Size.LG,
              ContentTabs.TAB.styles(s -> s.py(CssLength.rem(0.5)).px(CssLength.rem(1.5))));

  private static void tabs(ComponentStyle<ContentTabs> scope) {
    var glow = Shadow.inset(CssLength.zero(), CssLength.px(12), CssLength.px(-10),
        CssColor.srgb(0xc4a7ff, 0.65));
    var left = glow.offsetX(CssLength.px(12));
    var right = glow.offsetX(CssLength.px(-12));
    var edges = Keyframes.named("tab-edges")
        .start(s -> s.shadow(right))
        .at(10, s -> s.shadow(right, left))
        .at(90, s -> s.shadow(right, left))
        .end(s -> s.shadow(glow, left));
    scope
      .root(s -> s.block().minInlineSize(CssLength.zero()))
      .part(ContentTabs.TAB_LIST, s -> s.flex().itemsCenter().gap(CssLength.rem(1))
          .overflowX(Overflow.AUTO).py(CssLength.rem(0.25))
          .animation(Animation.ownScroll(edges).along(TimelineAxis.INLINE)))
      .part(ContentTabs.TAB, s -> s.inlineFlex().itemsCenter().flexShrink(0)
          .bg(CssColor.transparent()).border(Border.none()).textColor(MUTED)
          .whiteSpace(WhiteSpace.NOWRAP).cursor(Cursor.POINTER)
          .p(CssLength.zero()).fontWeight(400).fontSize(CssLength.rem(1)).lineHeight(1.5)
          .on(State.FOCUS_VISIBLE, focus -> focus
              .outline(Border.solid(CssLength.px(2), CssColor.white()))
              .outlineOffset(CssLength.px(-2))))
      .part(ContentTabs.SELECTED_TAB, s -> s
          .on(Media.FORCED_COLORS, forced -> forced.underline()));
  }

  private static void frameworks(ComponentStyle<ContentTabs> scope) {
    scope
        .part(ContentTabs.TAB_LIST, s -> s.gap(CssLength.rem(1.5)))
        .part(ContentTabs.TAB, s -> s.inlineSize(CssLength.rem(4.5)))
        .part(ContentTabs.LABEL, label -> label.before(logo -> logo
            .css("border", "2px solid var(--astro-gray-300)").filter(CssFilter.grayscale(1))))
        .part(ContentTabs.LABEL.whenParent(State.SELECTED), label -> label
            .css("color", "var(--accent)").before(logo -> logo
                .borderColor(CssColor.currentColor()).filterNone()))
        .on(HomePage.WIDTHS.only(HomePage.Width.PHONE), phone -> phone
            .part(ContentTabs.TAB_LIST, s -> s.gap(CssLength.rem(1)))
            .part(ContentTabs.TAB, s -> s.inlineSize(CssLength.rem(3.25))));
  }

  private static void categories(ComponentStyle<ContentTabs> scope) {
    var pill = CssColor.srgb(0xffffff, 0.05);
    var ink = CssColor.srgb(0x6021ab);
    scope
        .part(ContentTabs.TAB, s -> s.rounded(Tokens.RADIUS_FULL).bg(pill)
            .on(State.HOVER, h -> h.bg(pill)))
        .part(ContentTabs.SELECTED_TAB, s -> s
            .bg(CssColor.white()).textColor(ink)
            .on(State.HOVER, h -> h.bg(CssColor.white()).textColor(ink)));
  }

  static Theme theme() {
    return Theme.defaults()
        .withColorScheme(ColorScheme.DARK)
        .with(Tokens.FONT_BODY, FontStack.of(FontStack.named("Inter"), FontStack.Generic.SYSTEM_UI))
        .with(
            Tokens.FONT_MONO,
            FontStack.of(FontStack.named("MDIO"), FontStack.Generic.UI_MONOSPACE));
  }
}
