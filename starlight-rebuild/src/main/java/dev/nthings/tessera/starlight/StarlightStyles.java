package dev.nthings.tessera.starlight;

import dev.nthings.tessera.css.Animatable;
import dev.nthings.tessera.css.Background;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.Breakpoints;
import dev.nthings.tessera.css.Container;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssContent;
import dev.nthings.tessera.css.CssDuration;
import dev.nthings.tessera.css.CssFilter;
import dev.nthings.tessera.css.CssImage;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Cursor;
import dev.nthings.tessera.css.Easing;
import dev.nthings.tessera.css.GridPlacement;
import dev.nthings.tessera.css.GridTemplate;
import dev.nthings.tessera.css.GridTrack;
import dev.nthings.tessera.css.ImageLayer;
import dev.nthings.tessera.css.Layout;
import dev.nthings.tessera.css.Media;
import dev.nthings.tessera.css.Overflow;
import dev.nthings.tessera.css.ResponsiveGrid;
import dev.nthings.tessera.css.ScopeStyle;
import dev.nthings.tessera.css.ScrollbarGutter;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.StyleBlock;
import dev.nthings.tessera.css.TextAlign;
import dev.nthings.tessera.css.TextWrap;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.TrackList;
import dev.nthings.tessera.css.Transform;
import dev.nthings.tessera.css.Transition;
import dev.nthings.tessera.css.Typography;

/// Document-level Starlight layout, color, and type that no Tessera component owns.
final class StarlightStyles {

  private static final Container PAGE = Container.named("starlight", Container.Type.INLINE_SIZE);

  private enum Width { PHONE, TABLET, DESKTOP }

  private static final Breakpoints<Width> WIDTHS = Breakpoints.of(PAGE, Width.PHONE)
      .at(CssLength.rem(50), Width.TABLET)
      .at(CssLength.rem(75), Width.DESKTOP);

  private static final Typography HEADING = Typography.empty().weight(600).lineHeight(1.2);
  private static final Typography DISPLAY = HEADING.size(CssLength.rem(4)).wrap(TextWrap.BALANCE);
  private static final Typography DOC_TITLE = HEADING.size(CssLength.rem(2.625));
  private static final Typography FEATURE_TITLE = HEADING.size(CssLength.rem(1.5));

  static final StyleBlock SUBHEADING = s -> s.textColor(Tokens.TEXT_PRIMARY)
      .lineHeight(1.2).fontSize(CssLength.rem(1.8))
      .on(WIDTHS.below(Width.TABLET), phone -> phone.fontSize(CssLength.rem(1.5)));

  private StarlightStyles() {}

  static void apply(ScopeStyle document) {
    document.styles(StarlightStyles::base).styles(StarlightStyles::responsive);
  }

  private static void base(ScopeStyle document) {
    var logo =
        CssImage.lightDark(
            CssImage.url(StarlightAssets.LOGO_LIGHT), CssImage.url(StarlightAssets.LOGO_DARK));
    document
        .root(
            s -> s.scrollbarGutter(ScrollbarGutter.AUTO).scrollPaddingBlockStart(CssLength.rem(5)))
        .select(
            "body",
            s ->
                s.bg(Tokens.SURFACE_CANVAS)
                    .textColor(Tokens.TEXT_MUTED)
                    .lineHeight(1.75)
                    .m(CssLength.zero()))
        .select(".page", s -> s.container(PAGE).flex().flexCol().minBlockSize(CssLength.dvh(100)))
        .select(
            ".splash",
            s ->
                s.backgroundImage(
                    CssImage.linearGradient(
                        215,
                        new CssImage.Stop(
                            StarlightTheme.hexLightDark(0x7c6cf0, 0x6b5ce0).mixTransparent(20),
                            CssLength.pct(0)),
                        new CssImage.Stop(CssColor.transparent(), CssLength.pct(40))),
                    CssImage.radialGradient(
                        new CssImage.Stop(
                            StarlightTheme.hexLightDark(0x7c6cf0, 0x6b5ce0).mixTransparent(20),
                            CssLength.pct(0)),
                        new CssImage.Stop(CssColor.transparent(), CssLength.pct(70)))))
        .select(
            ".site-header",
            s ->
                s.sticky()
                    .insetBlockStart(CssLength.zero())
                    .zIndex(10)
                    .bg(StarlightTheme.nav())
                    .backdropFilter(CssFilter.blur(CssLength.px(16))))
        .select(".splash .site-header", s -> s.bg(CssColor.transparent()))
        .select(
            ".header-bar",
            s ->
                s.flex()
                    .itemsCenter()
                    .gap(CssLength.rem(1))
                    .px(CssLength.rem(1.5))
                    .minBlockSize(CssLength.rem(4)))
        .select(
            ".site-title",
            s ->
                s.block()
                    .inlineSize(CssLength.rem(10.0625))
                    .aspectRatio(161, 40)
                    .background(
                        Background.over(CssColor.transparent(), ImageLayer.of(logo).contain())))
        .select(".theme-select > svg", s -> s.hidden())
        .select(
            ":root:not([data-color-scheme]) .theme-auto, :root[data-color-scheme=light] .theme-light, :root[data-color-scheme=dark] .theme-dark",
            s -> s.block())
        .select(".theme-select select:focus-visible", s -> s.focusRing(Tokens.ACCENT_PRIMARY))
        .select(
            ".search-trigger",
            s ->
                s.bg(Tokens.SURFACE_CARD)
                    .border(Border.hairline(Tokens.BORDER_SUBTLE))
                    .rounded(CssLength.rem(0.5))
                    .minBlockSize(CssLength.rem(2.5)))
        .select(
            ".header-right",
            s -> s.flex().itemsCenter().gap(CssLength.rem(0.75)).ms(CssLength.auto()))
        .select(
            ".social",
            s -> s.inlineFlex().itemsCenter().textColor(Tokens.ACCENT_PRIMARY).textDecorationNone())
        .select(
            ".theme-select, .lang-select",
            s ->
                s.inlineFlex()
                    .itemsCenter()
                    .gap(CssLength.rem(0.35))
                    .textColor(Tokens.TEXT_MUTED)
                    .fontSize(Tokens.FONT_SIZE_SM))
        .select(
            ".lang-select select",
            s ->
                s.bg(CssColor.transparent())
                    .border(Border.none())
                    .textColor(Tokens.TEXT_MUTED)
                    .fontSize(Tokens.FONT_SIZE_SM))
        .select(".menu-button, .compact-search, .mobile-toc", s -> s.hidden())
        .select(".docs-frame", s -> s.grid().itemsStart().gridColumns(TrackList.equal(1)))
        .select(
            ".sidebar",
            s ->
                s.bg(Tokens.SURFACE_CANVAS)
                    .px(CssLength.rem(1))
                    .py(CssLength.rem(1))
                    .overflowY(Overflow.AUTO)
                    .sticky()
                    .insetBlockStart(CssLength.rem(4))
                    .maxBlockSize(CssLength.dvh(100).minus(CssLength.rem(4))))
        .select(
            ".sidebar-groups, .sidebar ul",
            s -> s.listStyleNone().p(CssLength.zero()).m(CssLength.zero()))
        .select(
            ".sidebar summary",
            s ->
                s.fontWeight(600)
                    .textColor(Tokens.TEXT_PRIMARY)
                    .py(CssLength.rem(0.35))
                    .cursor(Cursor.POINTER))
        .select(
            ".sidebar a",
            s ->
                s.block()
                    .px(CssLength.rem(0.6))
                    .py(CssLength.rem(0.125))
                    .rounded(CssLength.rem(0.35))
                    .textColor(Tokens.TEXT_MUTED)
                    .textDecorationNone()
                    .fontSize(Tokens.FONT_SIZE_SM))
        .select(
            ".sidebar a.current",
            s -> s.bg(Tokens.ACCENT_PRIMARY).textColor(CssColor.white()).fontWeight(600))
        .select(
            ".docs-main",
            s ->
                s.grid()
                    .itemsStart()
                    .gridColumns(TrackList.equal(1))
                    .minInlineSize(CssLength.zero()))
        .select(".doc-title", s -> s.typography(DOC_TITLE).textColor(Tokens.TEXT_PRIMARY))
        .select(".sl-markdown a, .doc-article a", s -> s.textColor(Tokens.ACCENT_TEXT))
        .select(
            ".toc-rail",
            s ->
                s.sticky()
                    .p(CssLength.rem(1))
                    .borderInlineStart(Border.hairline(Tokens.BORDER_SUBTLE))
                    .insetBlockStart(CssLength.rem(4))
                    .maxBlockSize(CssLength.dvh(100).minus(CssLength.rem(4)))
                    .overflowY(Overflow.AUTO)
                    .fontSize(Tokens.FONT_SIZE_SM))
        .select(
            ".page-meta",
            s ->
                s.flex()
                    .justifyBetween()
                    .textColor(Tokens.TEXT_MUTED)
                    .fontSize(Tokens.FONT_SIZE_SM)
                    .mt(CssLength.rem(2)))
        .select(".wide-search", s -> s.inlineSize(CssLength.rem(22)))
        .select(".doc-article", s -> s.minInlineSize(CssLength.zero()).p(CssLength.rem(2.25)))
        .select(
            ".doc-title",
            s ->
                s.pb(CssLength.rem(1.5))
                    .borderBlockEnd(
                        Border.hairline(StarlightTheme.hexLightDark(0xedeef3, 0x353841))))
        .select(
            ".sl-markdown",
            s -> s.mt(CssLength.rem(1.5)).token(Tokens.FONT_SIZE_2XL, CssLength.px(35)))
        .select(".sl-markdown section", s -> s.mt(CssLength.rem(3)))
        .select(".sl-markdown h2", s -> s.textColor(Tokens.TEXT_PRIMARY).lineHeight(1.2))
        .select(".sl-markdown section > *", s -> s.minInlineSize(CssLength.zero()))
        .select(".drawer-sidebar", s -> s.p(CssLength.zero()));
  }

  static void home(ScopeStyle scope) {
    var hero = ResponsiveGrid.of(WIDTHS, width -> switch (width) {
      case PHONE -> GridTemplate.of("star", "copy");
      case TABLET, DESKTOP -> GridTemplate.of("copy star")
          .columns(GridTrack.fr(1.75), GridTrack.fr(1));
    });
    scope
        .select(
            ".hero",
            s ->
                s.styles(hero)
                    .itemsCenter()
                    .gap(CssLength.rem(2))
                    .styles(Layout.center(CssLength.rem(67.5)))
                    .py(CssLength.rem(8)))
        .select(
            ".hero-title",
            s ->
                s.typography(DISPLAY).textColor(Tokens.TEXT_PRIMARY))
        .select(".hero-star", s -> s.inlineSize(CssLength.min(CssLength.rem(24), CssLength.pct(100))))
        .select(".hero-actions a", s -> s
            .on(State.FOCUS_VISIBLE, focus -> focus.focusRing(Tokens.ACCENT_PRIMARY)))
        .select(".hero-cta svg", s -> s.transition(
            Transition.of(CssDuration.ms(180), Easing.easeOut(), Animatable.TRANSFORM).whenMotionSafe()))
        .select(".hero-cta:is(:hover, :focus-visible) svg", s -> s
            .on(Media.MOTION_SAFE, safe -> safe.transform(Transform.translateX(CssLength.px(3)))))
        .select(
            ".hero-cta",
            s ->
                s.inlineFlex()
                    .itemsCenter()
                    .gap(CssLength.rem(0.4))
                    .px(CssLength.rem(1.25))
                    .py(CssLength.rem(0.9))
                    .rounded(Tokens.RADIUS_FULL)
                    .bg(StarlightTheme.accentFill())
                    .textColor(CssColor.white())
                    .textDecorationNone()
                    .fontWeight(400))
        .select(
            ".hero-github",
            s ->
                s.inlineFlex()
                    .itemsCenter()
                    .gap(CssLength.rem(0.4))
                    .textColor(Tokens.TEXT_PRIMARY)
                    .transition(Transition.controlFeedback())
                    .on(State.anyOf(State.HOVER, State.FOCUS_VISIBLE), h -> h.textColor(Tokens.ACCENT_TEXT))
                    .textDecorationNone()
                    .fontWeight(400))
        .select(
            ".feature-grid",
            s ->
                s.grid()
                    .gap(CssLength.rem(1.5))
                    .styles(Layout.center(CssLength.rem(67.5))))
        .select(
            ".feature-card",
            s -> s.p(CssLength.rem(2.5)).flex().flexCol().gap(CssLength.rem(1)))
        .select(
            ".feature-title",
            s ->
                s.flex()
                    .itemsCenter()
                    .gap(CssLength.rem(0.75))
                    .typography(FEATURE_TITLE)
                    .textColor(Tokens.TEXT_PRIMARY)
                    .m(CssLength.zero()))
        .select(
            ".feature-icon",
            s ->
                s.inlineFlex()
                    .itemsCenter()
                    .justifyCenter()
                    .inlineSize(CssLength.rem(2))
                    .blockSize(CssLength.rem(2))
                    .rounded(CssLength.rem(0.35)))
        .select(".feature-icon svg", s -> s.inlineSize(CssLength.rem(1.15)).blockSize(CssLength.rem(1.15)))
        .select(".feature-icon-gold", s -> s.bg(StarlightTheme.hexLightDark(0xf8e3b0, 0x5a4314)))
        .select(".feature-icon-purple", s -> s.bg(StarlightTheme.hexLightDark(0xead6ff, 0x4a2468)))
        .select(".feature-icon-green", s -> s.bg(StarlightTheme.hexLightDark(0xd4f5c8, 0x1f4a22)))
        .select(".feature-icon-blue", s -> s.bg(StarlightTheme.hexLightDark(0xd6ddff, 0x1c2a66)))
        .select(".logo-wall, .testimonials", Layout.center(CssLength.rem(67.5)))
        .select(".section-title", s -> s.textAlign(TextAlign.CENTER)
            .typography(FEATURE_TITLE).textColor(Tokens.TEXT_PRIMARY)
            .mt(CssLength.rem(3)).mb(CssLength.rem(2.5)))
        .select(".logo-wall .section-title", s -> s.mt(CssLength.rem(2)).mb(CssLength.rem(1.5)))
        .select(".logo-grid", s -> s.styles(Layout.cluster(CssLength.rem(1.5))).rowGap(CssLength.rem(1)).justifyCenter()
            .listStyleNone().p(CssLength.zero())
            .textColor(StarlightTheme.hexLightDark(0x555962, 0xc1c3c8)))
        .select(".logo-grid svg", s -> s.block().blockSize(CssLength.rem(1.5))
            .inlineSize(CssLength.auto()))
        .select(".testimonial-grid", s -> s.grid().gap(CssLength.rem(5))
            .listStyleNone().p(CssLength.zero()))
        .select(".quote", s -> s.styles(Layout.stack(CssLength.em(0.75)))
            .ps(CssLength.rem(1.4375)).borderInlineStart(Border.hairline(Tokens.ACCENT_TEXT)))
        .select(".testimonial-footer", s -> s.flex().itemsCenter().gap(CssLength.rem(1))
            .mt(CssLength.rem(2)))
        .select(".avatar", s -> s.rounded(Tokens.RADIUS_FULL)
            .inlineSize(CssLength.rem(4)).blockSize(CssLength.rem(4)))
        .select(".person-name", s -> s.typography(FEATURE_TITLE)
            .textColor(Tokens.TEXT_PRIMARY).m(CssLength.zero()))
        .select(".person-handle", s -> s.textColor(Tokens.ACCENT_TEXT))
        .select(
            ".astro-credit",
            s ->
                s.maxInlineSize(CssLength.rem(40))
                    .mx(CssLength.auto())
                    .textAlign(TextAlign.CENTER)
                    .flex()
                    .flexCol()
                    .itemsCenter()
                    .gap(CssLength.rem(0.75))
                    .py(CssLength.rem(3)))
        .select(".astro-wordmark", s -> s.inlineSize(CssLength.rem(12)).blockSize(CssLength.auto()))
        .select(".astro-wordmark svg", s -> s.inlineSize(CssLength.rem(12)).blockSize(CssLength.auto()).textColor(Tokens.TEXT_PRIMARY))
        .root(s -> s.gap(CssLength.rem(4)))
        .select(".hero", s -> s.pb(CssLength.rem(4)))
        .select(".hero-copy", hero.area("copy"))
        .select(".hero-star", hero.area("star"))
        .select(".hero-tagline", s -> s.fontSize(CssLength.rem(1.25)).maxInlineSize(CssLength.rem(34)))
        .select(".hero-actions", s -> s.mt(CssLength.rem(1)))
        .select(".hero-actions svg", s -> s.inlineSize(CssLength.em(1.5)).blockSize(CssLength.em(1.5)))
        .select(".hero-star", s -> s.blockSize(CssLength.auto()).mx(CssLength.auto()));
    scope.on(WIDTHS.atLeast(Width.TABLET), q -> q
        .select(".feature-grid, .testimonial-grid", s -> s.gridColumns(TrackList.equal(2)))
        .select(".feature-grid > :nth-child(even)", s -> s.relative().insetBlockStart(CssLength.rem(5)))
        .select(".feature-grid", s -> s.pb(CssLength.rem(5))));
    scope.on(WIDTHS.below(Width.DESKTOP), q -> q
        .select(".hero-title", s -> s.fontSize(CssLength.rem(2.75))));
    scope.on(WIDTHS.below(Width.TABLET), q -> q
        .root(s -> s.gap(CssLength.rem(1)))
        .select(".hero", s -> s.py(CssLength.rem(1.5))
            .gap(CssLength.rem(1)).textAlign(TextAlign.CENTER))
        .select(".hero-star", s -> s.inlineSize(CssLength.rem(15.75)))
        .select(".hero-copy", s -> s.itemsCenter())
        .select(".hero-title", s -> s.fontSize(CssLength.px(29)).textWrap(TextWrap.WRAP))
        .select(".hero-tagline", s -> s.fontSize(CssLength.rem(1)))
        .select(".hero-actions", s -> s.justifyCenter().mt(CssLength.rem(0.625)).fontSize(Tokens.FONT_SIZE_SM))
        .select(".hero-cta", s -> s.py(CssLength.rem(0.5)))
        .select(".section-title, .person-name", s -> s.fontSize(CssLength.rem(1.25)))
        .select(".section-title", s -> s.mt(CssLength.rem(4)))
        .select(".logo-wall .section-title", s -> s.mb(CssLength.rem(2.5)))
        .select(".logo-grid", s -> s.gap(CssLength.rem(1)))
        .select(".logo-grid svg", s -> s.blockSize(CssLength.rem(1)))
        .select(".testimonial-grid", s -> s.gap(CssLength.rem(4.5)).fontSize(Tokens.FONT_SIZE_SM))
        .select(".quote", s -> s.ps(CssLength.rem(1.25)))
        .select(".testimonial-footer", s -> s.mt(CssLength.rem(1.25)))
        .select(".avatar", s -> s.inlineSize(CssLength.rem(3.5)).blockSize(CssLength.rem(3.5)))
        .select(".feature-grid", s -> s.gap(CssLength.rem(1)))
        .select(".feature-icon", s -> s.inlineSize(CssLength.rem(1.6875)).blockSize(CssLength.rem(1.6875)).flexShrink(0))
        .select(".feature-title", s -> s.gap(CssLength.rem(1)))
        .select(".feature-card", s -> s.p(CssLength.rem(1)).gap(CssLength.rem(0.5)).fontSize(Tokens.FONT_SIZE_SM))
        .select(".feature-title", s -> s.fontSize(CssLength.rem(1.25))));
  }

  private static void responsive(ScopeStyle document) {
    document.on(WIDTHS.atLeast(Width.TABLET), q -> q
        .select(".docs-frame:has(.sidebar)", s -> s.gridColumns(TrackList.of(CssLength.rem(18.75), GridTrack.flexible())))
        .select(".docs .wide-search", s -> s.ms(CssLength.rem(8.4))));
    document.on(WIDTHS.atLeast(Width.DESKTOP), q -> q
        .select(".docs-main:has(.toc-rail)", s -> s.gridColumns(TrackList.of(GridTrack.flexible(), CssLength.rem(22.5))))
        .select(".doc-article", s -> s.styles(Layout.center(CssLength.rem(49.5))).pt(CssLength.rem(2.5))));
    document.on(WIDTHS.below(Width.DESKTOP), q -> q
        .select(".toc-rail", s -> s.hidden())
        .select(".mobile-toc", s -> s.block().minBlockSize(CssLength.rem(3)).gridRow(GridPlacement.at(1)).bg(StarlightTheme.nav())
            .px(CssLength.rem(1)).py(CssLength.rem(0.375)).fontSize(CssLength.rem(.8125))
            .borderBlockEnd(Border.hairline(StarlightTheme.hexLightDark(0xedeef3, 0x353841))))
        .select(".mobile-toc:has(details:not([open]))", s -> s.flex().itemsCenter().after(label -> label
            .content(CssContent.decorative("Overview")).ms(CssLength.rem(.5))
            .textColor(Tokens.TEXT_PRIMARY)))
        .select(".doc-article", s -> s.p(CssLength.rem(1))));
    document.on(
        WIDTHS.below(Width.TABLET),
        q ->
            q.select(".header-bar", s -> s.px(CssLength.rem(1)).minBlockSize(CssLength.rem(3.5)))
                .select(".site-title", s -> s.inlineSize(CssLength.rem(8.0625)))
                .select(".header-right, .wide-search, .docs-frame > .sidebar", s -> s.hidden())
                .select(".compact-search", s -> s.block().ms(CssLength.auto()))
                .select(".menu-button", s -> s.block())
                .select(".sl-markdown section", s -> s.mt(CssLength.rem(2.5)))
                .select(".doc-article", s -> s.pt(CssLength.rem(2.5)))
                .select(".doc-title", s -> s.fontSize(CssLength.px(35)))
                .select(".sl-markdown", s -> s.token(Tokens.FONT_SIZE_2XL, CssLength.px(29))));
  }
}
