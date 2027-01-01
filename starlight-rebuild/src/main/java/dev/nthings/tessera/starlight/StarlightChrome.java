package dev.nthings.tessera.starlight;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.core.Elements.label;
import static dev.nthings.tessera.core.Elements.li;
import static dev.nthings.tessera.core.Elements.nav;
import static dev.nthings.tessera.core.Elements.option;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.core.Elements.span;
import static dev.nthings.tessera.core.Elements.ul;

import dev.nthings.tessera.components.ColorSchemeSelect;
import dev.nthings.tessera.components.Drawer;
import dev.nthings.tessera.components.SearchPalette;
import dev.nthings.tessera.core.AriaCurrent;
import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Shadow;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.document.PageAddress;
import dev.nthings.tessera.document.components.SocialMeta;
import dev.nthings.tessera.document.components.TableOfContents;
import dev.nthings.tessera.site.SiteNavigation;
import dev.nthings.tessera.site.SiteRoute;
import java.util.List;

/// Shared Starlight chrome: header, search, theme and language controls, sidebar, and outline.
final class StarlightChrome {
  static Content wrap(SiteRoute route, List<SiteRoute> routes) {
    var document = route.document();
    var splash = route.path().equals("/");
    var docs = "Docs".equals(route.navigation().group());
    var search =
        SiteNavigation.searchPalette(routes, "Docs")
            .scopeId("starlight-search")
            .placeholder("Search")
            .triggerLabel("Search")
            .index("/search-index.json");
    var menu = Drawer.of("Menu").scopeId("starlight-menu").side(Drawer.Side.INLINE_START);
    if (docs) {
      menu.body(sidebar(route.address(), true));
    }

    var page =
        div()
            .attr("class", splash ? "page splash" : "page docs")
            .child(skipLink())
            .child(header(search, menu, docs))
            .child(frame(route, routes, splash, docs));
    if (docs) {
      page.child(Documents.deferred(menu, 20));
    }
    return page.child(Documents.deferred(search, 30))
        .child(
            SocialMeta.of(document.title())
                .withDescription(document.description())
                .withImage(StarlightAssets.OG)
                .withSiteName("Starlight"));
  }

  private static TagElement skipLink() {
    return a("#starlight-main", "Skip to content")
        .fixed().insetInlineStart(CssLength.rem(1)).insetBlockStart(CssLength.rem(-8))
        .zIndex(100).px(CssLength.rem(1)).py(CssLength.rem(.5))
        .bg(Tokens.SURFACE_CANVAS).textColor(Tokens.TEXT_PRIMARY)
        .on(State.FOCUS_VISIBLE, s -> s.insetBlockStart(CssLength.rem(1)).focusRing(Tokens.ACCENT_TEXT));
  }

  private static Content frame(
      SiteRoute route, List<SiteRoute> routes, boolean splash, boolean docs) {
    var body = route.document().body();
    if (splash) {
      return Elements.main()
          .attr("class", "splash-main")
          .id(ElementRef.page("starlight-main"))
          .tabIndex(-1)
          .child(body);
    }
    var article =
        Elements.article()
            .attr("class", "doc-article")
            .child(h1(route.document().title()).attr("class", "doc-title"))
            .child(body);
    if (docs) {
      if (route.address().isCurrent("/getting-started/")) {
        article.child(meta());
      }
      article.child(SiteNavigation.docPager(routes, route.address()));
    }
    var main =
        Elements.main()
            .attr("class", "docs-main")
            .id(ElementRef.page("starlight-main"))
            .tabIndex(-1)
            .child(article);
    if (docs) {
      main.child(
          div()
              .attr("class", "mobile-toc")
              .child(
                  TableOfContents.of("On this page")
                      .scopeId("mobile-outline")
                      .levels(2, 3)
                      .initiallyCollapsed()
                      .scopeStyles(scope ->
                          scope
                              .part(
                                  TableOfContents.DISCLOSURE,
                                  s -> s.border(Border.none()).ps(CssLength.zero()))
                              .part(
                                  TableOfContents.SUMMARY,
                                  s ->
                                      s.inlineFlex()
                                          .gap(CssLength.rem(1))
                                          .fontSize(CssLength.rem(.8125))
                                          .fontWeight(400)
                                          .lineHeight(1.85)
                                          .bg(Tokens.SURFACE_CANVAS)
                                          .px(CssLength.rem(0.75))
                                          .py(CssLength.rem(0.25))
                                          .rounded(Tokens.RADIUS_MD)
                                          .border(Border.hairline(Tokens.BORDER_SUBTLE))))));
      main =
          main.child(
              Elements.aside()
                  .attr("class", "toc-rail")
                  .child(
                      TableOfContents.of("Page outline")
                          .levels(2, 3)
                          .scopeStyles(scope ->
                              scope
                                  .part(
                                      TableOfContents.DISCLOSURE,
                                      s -> s.border(Border.none()).ps(CssLength.zero()))
                                  .part(
                                      TableOfContents.SUMMARY,
                                      s ->
                                          s.p(CssLength.zero())
                                              .fontSize(CssLength.rem(1.125))
                                              .lineHeight(1.25)
                                              .textColor(Tokens.TEXT_PRIMARY)
                                              .mb(CssLength.rem(0.5)))
                                  .part(
                                      TableOfContents.LINK,
                                      s ->
                                          s.py(CssLength.zero())
                                              .px(CssLength.rem(0.5))
                                              .lineHeight(1.6))
                                  .part(
                                      TableOfContents.linkAtLevel(3),
                                      s -> s.ps(CssLength.rem(1.5)).fontSize(Tokens.FONT_SIZE_SM))
                                  .part(
                                      TableOfContents.CURRENT,
                                      s ->
                                          s.bg(CssColor.transparent())
                                              .borderInlineStart(Border.none())
                                              .fontWeight(500)
                                              .textColor(Tokens.ACCENT_TEXT)))));
    }
    var layout = div().attr("class", "docs-frame");
    if (docs) {
      layout.child(sidebar(route.address(), false));
    }
    return layout.child(main);
  }

  private static TagElement header(SearchPalette search, Drawer menu, boolean showMenu) {
    var brand =
        a("/")
            .attr("class", "site-title")
            .child(span("Starlight").visuallyHidden());

    var searchTrigger =
        search
            .triggerButton()
            .attr("class", "search-trigger")
            .inlineSize(CssLength.min(CssLength.rem(22), CssLength.pct(100)));

    var language =
        label()
            .attr("class", "lang-select")
            .child(span().visuallyHidden().text("Select language"))
            .child(StarlightIcons.language())
            .child(
                Elements.select()
                    .ariaLabel("Select language")
                    .child(option("en", "English").boolAttr("selected")));

    var right =
        div()
            .attr("class", "header-right")
            .child(
                a("https://github.com/withastro/starlight")
                    .attr("class", "social")
                    .ariaLabel("GitHub")
                    .child(StarlightIcons.github()))
            .child(
                a("https://astro.build/chat")
                    .attr("class", "social")
                    .ariaLabel("Discord")
                    .child(StarlightIcons.discord()))
            .child(themeSelect())
            .child(language);

    var bar =
        div().attr("class", "header-bar").child(brand)
            .child(span().attr("class", "wide-search").child(searchTrigger))
            .child(span().attr("class", "compact-search").child(search.triggerIcon().fontSize(CssLength.rem(1.125)).inlineSize(CssLength.rem(2))))
            .child(right);
    if (showMenu) {
      bar.child(
          span()
              .attr("class", "menu-button")
              .child(menu.triggerButton("☰").toTagElement().ariaLabel("Menu")
                  .inlineSize(CssLength.rem(2)).blockSize(CssLength.rem(2)).p(CssLength.zero())
                  .rounded(Tokens.RADIUS_FULL).bg(Tokens.SURFACE_CARD).border(Border.none())
                  .shadow(Shadow.drop(CssLength.px(3), CssLength.px(6), CssColor.srgb(0, .16)))));
    }
    return Elements.header().attr("class", "site-header").child(bar);
  }

  private static TagElement themeSelect() {
    return div()
        .attr("class", "theme-select")
        .child(StarlightIcons.display().attr("class", "theme-auto"))
        .child(StarlightIcons.sun().attr("class", "theme-light"))
        .child(StarlightIcons.moon().attr("class", "theme-dark"))
        .child(
            ColorSchemeSelect.of("Select theme")
                .labels("Auto", "Light", "Dark")
                .animated()
                .scopeStyles(scope -> scope.part(ColorSchemeSelect.CONTROL, control -> control
                    .bg(CssColor.transparent())
                    .border(Border.none())
                    .textColor(Tokens.TEXT_MUTED)
                    .fontSize(Tokens.FONT_SIZE_SM))));
  }

  private static TagElement sidebar(PageAddress here, boolean drawer) {
    var list = ul().attr("class", "sidebar-groups");
    for (var group : StarlightNav.GROUPS) {
      var items = ul();
      for (var item : group.items()) {
        var link = a(item.href()).child(span(item.label()));
        if (here.isCurrent(item.href())) {
          link.ariaCurrent(AriaCurrent.PAGE).attr("class", "current");
        }
        items.child(li(link));
      }
      list.child(
          li(
              Elements.details()
                  .boolAttr("open")
                  .child(Elements.summary(group.label()))
                  .child(items)));
    }
    var nav = nav().ariaLabel("Main").attr("class", drawer ? "sidebar drawer-sidebar" : "sidebar").child(list);
    return drawer ? nav.child(themeSelect()) : nav;
  }

  private static TagElement meta() {
    return div()
        .attr("class", "page-meta")
        .child(
            a("https://github.com/withastro/starlight/edit/main/docs/src/content/docs/getting-started.mdx")
                .text("Edit page"))
        .child(
            p()
                .child(span("Last updated: "))
                .child(Elements.el(dev.nthings.tessera.core.HtmlTag.TIME).attr("datetime", "2025-10-15").text("Oct 15, 2025")));
  }
}
