package dev.nthings.tessera.starlight;

import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssFilter;
import dev.nthings.tessera.css.CssImage;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Cursor;
import dev.nthings.tessera.css.GridTrack;
import dev.nthings.tessera.css.Overflow;
import dev.nthings.tessera.css.ScopeStyle;
import dev.nthings.tessera.css.TextAlign;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.TrackList;

/// Document-level Starlight layout, color, and type that no Tessera component owns.
final class StarlightStyles {

  private StarlightStyles() {}

  static void apply(ScopeStyle document) {
    document
        .root(s -> s.scrollPaddingBlockStart(CssLength.rem(5)))
        .select(
            "body",
            s ->
                s.bg(Tokens.SURFACE_CANVAS)
                    .textColor(Tokens.TEXT_MUTED)
                    .lineHeight(1.75)
                    .m(CssLength.zero()))
        .select(
            ".page",
            s -> s.flex().flexCol().minBlockSize(CssLength.dvh(100)))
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
                    .flexWrap()
                    .itemsCenter()
                    .gap(CssLength.rem(1))
                    .px(CssLength.rem(1.5))
                    .minBlockSize(CssLength.rem(4)))
        .select(".site-title", s -> s.inlineFlex().itemsCenter().textDecorationNone())
        .select(".logo-light", s -> s.hidden())
        .select(":root[data-resolved-theme=\"light\"] .logo-dark", s -> s.hidden())
        .select(":root[data-resolved-theme=\"light\"] .logo-light", s -> s.block())
        .select(":root[data-color-scheme=\"light\"] .logo-dark", s -> s.hidden())
        .select(":root[data-color-scheme=\"light\"] .logo-light", s -> s.block())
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
            s ->
                s.inlineFlex()
                    .itemsCenter()
                    .textColor(Tokens.ACCENT_PRIMARY)
                    .textDecorationNone())
        .select(
            ".theme-select, .lang-select",
            s ->
                s.inlineFlex()
                    .itemsCenter()
                    .gap(CssLength.rem(0.35))
                    .textColor(Tokens.TEXT_MUTED)
                    .fontSize(Tokens.FONT_SIZE_SM))
        .select(
            ".theme-select select, .lang-select select",
            s ->
                s.bg(CssColor.transparent())
                    .border(Border.none())
                    .textColor(Tokens.TEXT_MUTED)
                    .fontSize(Tokens.FONT_SIZE_SM))
        .select(".menu-button", s -> s.hidden())
        .select(
            ".hero",
            s ->
                s.grid()
                    .itemsCenter()
                    .gap(CssLength.rem(2))
                    .maxInlineSize(CssLength.rem(72))
                    .mx(CssLength.auto())
                    .py(CssLength.rem(4)))
        .select(
            ".hero-title",
            s ->
                s.fontSize(CssLength.fluid(CssLength.rem(2.2), CssLength.rem(4), CssLength.rem(4)))
                    .textColor(Tokens.TEXT_PRIMARY)
                    .maxInlineSize(CssLength.ch(16)))
        .select(".hero-star", s -> s.inlineSize(CssLength.min(CssLength.rem(25), CssLength.pct(100))))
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
                    .fontWeight(600))
        .select(
            ".hero-github",
            s ->
                s.inlineFlex()
                    .itemsCenter()
                    .gap(CssLength.rem(0.4))
                    .textColor(Tokens.TEXT_PRIMARY)
                    .textDecorationNone()
                    .fontWeight(600))
        .select(
            ".feature-grid",
            s ->
                s.grid()
                    .gap(CssLength.rem(1))
                    .maxInlineSize(CssLength.rem(72))
                    .mx(CssLength.auto()))
        .select(
            ".feature-card",
            s -> s.p(CssLength.rem(1.5)).rounded(CssLength.rem(0.25)).flex().flexCol().gap(CssLength.rem(0.75)))
        .select(
            ".feature-title",
            s ->
                s.flex()
                    .itemsCenter()
                    .gap(CssLength.rem(0.75))
                    .fontSize(CssLength.rem(1.5))
                    .fontWeight(600)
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
        .select(
            ".section-title",
            s ->
                s.textAlign(TextAlign.CENTER)
                    .fontSize(CssLength.rem(1.5))
                    .textColor(Tokens.TEXT_PRIMARY)
                    .mt(CssLength.rem(3)))
        .select(
            ".logo-grid",
            s ->
                s.flex()
                    .flexWrap()
                    .justifyCenter()
                    .gap(CssLength.rem(1.5))
                    .listStyleNone()
                    .p(CssLength.zero())
                    .textColor(StarlightTheme.hexLightDark(0x555962, 0xc1c3c8)))
        .select(".logo-grid svg", s -> s.blockSize(CssLength.rem(1.6)).inlineSize(CssLength.auto()))
        .select(
            ".testimonial-grid",
            s ->
                s.grid()
                    .gap(CssLength.rem(3))
                    .listStyleNone()
                    .p(CssLength.zero())
                    .maxInlineSize(CssLength.rem(72))
                    .mx(CssLength.auto()))
        .select(".quote", s -> s.ps(CssLength.rem(1.25)).borderInlineStart(Border.solid(CssLength.px(1), Tokens.ACCENT_TEXT)))
        .select(".testimonial-footer", s -> s.flex().itemsCenter().gap(CssLength.rem(1)).mt(CssLength.rem(1)))
        .select(".avatar", s -> s.rounded(Tokens.RADIUS_FULL))
        .select(".person-name", s -> s.textColor(Tokens.TEXT_PRIMARY).m(CssLength.zero()))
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
        .select(
            ".docs-frame",
            s -> s.grid().itemsStart())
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
        .select(".sidebar-groups, .sidebar ul", s -> s.listStyleNone().p(CssLength.zero()).m(CssLength.zero()))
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
                    .py(CssLength.rem(0.3))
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
                    .gap(CssLength.rem(1.5))
                    .px(CssLength.rem(1.5))
                    .py(CssLength.rem(1.5))
                    .minInlineSize(CssLength.zero()))
        .select(".doc-title", s -> s.fontSize(CssLength.rem(2.625)).lineHeight(1.2).textColor(Tokens.TEXT_PRIMARY))
        .select(".sl-markdown a, .doc-article a", s -> s.textColor(Tokens.ACCENT_TEXT))
        .select(
            ".toc-rail",
            s ->
                s.hidden()
                    .sticky()
                    .insetBlockStart(CssLength.rem(5))
                    .fontSize(Tokens.FONT_SIZE_SM))
        .select(".page-meta", s -> s.flex().justifyBetween().textColor(Tokens.TEXT_MUTED).fontSize(Tokens.FONT_SIZE_SM).mt(CssLength.rem(2)))
        .select(".code-block-wrapper", s -> s.relative())
        .select(".astro-wordmark svg", s -> s.inlineSize(CssLength.rem(12)).blockSize(CssLength.auto()).textColor(Tokens.TEXT_PRIMARY))
        .select(
            "[data-copy-code]",
            s ->
                s.absolute()
                    .insetBlockStart(CssLength.rem(0.5))
                    .insetInlineEnd(CssLength.rem(0.5))
                    .bg(Tokens.SURFACE_CARD)
                    .border(Border.hairline(Tokens.BORDER_SUBTLE))
                    .rounded(Tokens.RADIUS_SM)
                    .px(CssLength.rem(0.5))
                    .py(CssLength.rem(0.25))
                    .fontSize(Tokens.FONT_SIZE_XS));

    document
        .select(".hero", s -> s.gridColumns(TrackList.of(GridTrack.fr(1), GridTrack.fr(1))))
        .select(".feature-grid", s -> s.gridColumns(TrackList.equal(2)))
        .select(".testimonial-grid", s -> s.gridColumns(TrackList.equal(2)))
        .select(
            ".docs .docs-frame",
            s -> s.gridColumns(TrackList.of(CssLength.rem(18.75), GridTrack.fr(1))))
        .select(
            ".docs .docs-main",
            s -> s.gridColumns(TrackList.of(GridTrack.fr(1), CssLength.rem(16))))
        .select(".toc-rail", s -> s.block())
        .select(".menu-button", s -> s.hidden());
  }
}
