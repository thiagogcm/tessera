package dev.nthings.tessera.rebuild.redux;

import module java.base;
import module dev.nthings.tessera.compiler;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

final class Chrome {
  static final Container PAGE = Container.named("redux-page", Container.Type.INLINE_SIZE);
  enum Width { PHONE, DESKTOP, FULL_NAV }

  static final Breakpoints<Width> WIDTHS = Breakpoints.of(PAGE, Width.PHONE)
      .at(px(997), Width.DESKTOP)
      .at(px(1160), Width.FULL_NAV);

  static final CssLength NAV = rem(3.75);

  static Content wrap(SiteRoute page, List<SiteRoute> pages) {
    var here = page.address();
    var search =
        SiteNavigation.searchPalette(pages, "Docs")
            .scopeId("redux-search")
            .placeholder("Search docs")
            .triggerLabel("Search")
            .index("/search-index.json");
    var menu = Drawer.of("Redux").scopeId("site-menu").side(Drawer.Side.INLINE_START);
    menu.body(drawerBody(here));

    var header =
        StickyHeader.of(
                div()
                    .px(rem(1))
                    .minBlockSize(NAV)
                    .flex()
                    .itemsCenter()
                    .justifyBetween()
                    .gap(rem(0.75))
                    .on(WIDTHS.only(Width.PHONE), s -> s.minBlockSize(px(55)).ps(px(9)))
                    .children(
                        div()
                            .flex()
                            .itemsCenter()
                            .gap(rem(0.75))
                            .on(WIDTHS.only(Width.PHONE), s -> s.gap(px(5)))
                            .children(
                                div()
                                    .on(WIDTHS.only(Width.FULL_NAV), s -> s.hidden())
                                    .child(Button.icon("Toggle navigation bar", FeatureIcons.menu())
                                        .command(menu.dialogRef(), BuiltinCommand.SHOW_MODAL).toTagElement()
                                        .fontSize(px(20))),
                                brand(),
                                div().on(WIDTHS.below(Width.FULL_NAV), s -> s.hidden())
                                    .child(libraries("library-switcher"))),
                        div()
                            .flex()
                            .itemsCenter()
                            .ms(auto())
                            .gap(rem(0.15))
                            .on(WIDTHS.below(Width.FULL_NAV), s -> s.hidden())
                            .children(desktopLinks(here)),
                        div()
                            .flex()
                            .itemsCenter()
                            .gap(rem(0.35))
                            .children(
                                ColorSchemeToggle.of()
                                    .animated()
                                    .actionLabel(next -> switch (next) {
                                      case SYSTEM -> "Use system theme";
                                      case LIGHT -> "Switch to light theme";
                                      case DARK -> "Switch to dark theme";
                                    }),
                                search.triggerIcon())))
            .scopeId("site-header");

    return div()
        .container(PAGE)
        .minBlockSize(dvh(100))
        .flex()
        .flexCol()
        .bg(Tokens.SURFACE_CANVAS)
        .textColor(Tokens.TEXT_PRIMARY)
        .children(
            skipLink(),
            header,
            page.document().body(),
            siteFooter(),
            Documents.deferred(menu, 10),
            Documents.deferred(search, 20));
  }

  private static TagElement skipLink() {
    return a("#content", "Skip to content")
        .fixed().insetInlineStart(rem(1)).insetBlockStart(rem(-8))
        .zIndex(100).px(rem(1)).py(rem(.5))
        .bg(Tokens.SURFACE_CANVAS).textColor(Tokens.TEXT_PRIMARY)
        .on(State.FOCUS_VISIBLE, s -> s.insetBlockStart(rem(1)).focusRing(Tokens.ACCENT_TEXT));
  }

  static TagElement content(TagElement target) {
    return target.id(ElementRef.page("content")).tabIndex(-1).scrollMarginBlockStart(NAV);
  }

  private static Dropdown libraries(String id) {
    return Dropdown.of("Library: Redux")
            .scopeId(id)
            .unstyled()
            .triggerContent(label -> span().inlineFlex().itemsCenter().gap(rem(0.4))
                .children(span(label), Icon.stroked(14, Icon.path("M5 9l7 7 7-7"))))
            .scopeStyles(scope -> scope
                .part(Dropdown.TRIGGER, trigger -> trigger
                    .bg(CssColor.transparent()).border(Border.none())
                    .textColor(Tokens.TEXT_PRIMARY).fontSize(rem(1)).fontWeight(500)
                    .px(rem(0.5)).py(rem(0.6)).cursor(Cursor.POINTER)
                    .on(State.anyOf(State.HOVER, State.FOCUS_VISIBLE), hover -> hover.textColor(Tokens.ACCENT_TEXT))
                    .on(State.FOCUS_VISIBLE, focus -> focus.focusRing(Tokens.ACCENT_PRIMARY)))
                .part(Dropdown.PANEL, panel -> panel
                    .bg(Tokens.SURFACE_CARD).p(rem(0.5))
                    .minInlineSize(rem(12)).mt(rem(0.25))
                    .border(Border.hairline(Tokens.BORDER_SUBTLE)).rounded(Tokens.RADIUS_MD)
                    .shadow(Shadow.drop(px(6), px(18), CssColor.srgb(0, 0.15))))
                .part(Dropdown.ITEM, item -> item
                    .block().textColor(Tokens.TEXT_PRIMARY).textDecorationNone()
                    .px(rem(0.75)).py(rem(0.45)).rounded(Tokens.RADIUS_MD)
                    .on(State.anyOf(State.HOVER, State.FOCUS_VISIBLE), hover -> hover.bg(Tokens.SURFACE_SUBTLE))
                    .on(State.FOCUS_VISIBLE, focus -> focus.focusRing(Tokens.ACCENT_PRIMARY))))
            .item(Dropdown.Item.link(Catalog.href(Catalog.GETTING_STARTED), "Redux"))
            .item(
                Dropdown.Item.link(
                    Catalog.href("/toolkit/introduction/getting-started"), "Redux Toolkit"))
            .item(
                Dropdown.Item.link(
                    Catalog.href("/react-redux/introduction/getting-started"), "React Redux"))
            .item(
                Dropdown.Item.link(
                    Catalog.href("/reselect/introduction/getting-started"), "Reselect"));
  }

  private static TagElement brand() {
    return a("/")
        .flex()
        .itemsCenter()
        .gap(rem(0.5))
        .textDecorationNone()
        .textColor(Tokens.TEXT_PRIMARY)
        .children(
            Image.of("/img/redux.svg", "")
                .dimensions(32, 32).toTagElement().ariaHidden(true)
                .inlineSize(px(32)).blockSize(px(32)),
            span("Redux").fontWeight(700).fontSize(rem(1.05))
                .on(WIDTHS.only(Width.PHONE), s -> s.fontSize(px(15)).ms(px(7))));
  }

  private static List<Content> desktopLinks(PageAddress here) {
    var links = new ArrayList<Content>();
    links.add(Links.nav(here, Catalog.href(Catalog.GETTING_STARTED), "Getting Started"));
    links.add(Links.nav(here, Catalog.href("/tutorials/essentials/part-1-overview-concepts"), "Tutorial"));
    links.add(Links.nav(here, Catalog.href("/usage"), "Usage Guide"));
    links.add(Links.nav(here, Catalog.href("/api/api-reference"), "API"));
    links.add(Links.nav(here, Catalog.href("/faq"), "FAQ"));
    links.add(Links.nav(here, Catalog.href("/style-guide"), "Best Practices"));
    links.add(Links.external("https://www.github.com/reduxjs/redux", "GitHub"));
    links.add(Links.nav(here, Catalog.href(Catalog.GETTING_STARTED) + "#help-and-discussion", "Need help?"));
    return links;
  }

  private static TagElement drawerBody(PageAddress here) {
    var list = ul().listStyleNone().p(zero()).m(zero()).flex().flexCol();
    list.child(li(Links.nav(here, "/", "Home")));
    list.child(li(libraries("mobile-libraries")));
    for (var link : desktopLinks(here)) {
      list.child(li(link));
    }
    if (Catalog.isDocs(here.routePath())) {
      list.child(li(Sidebar.docsNav(here.routePath())));
    }
    return list;
  }

  static TagElement siteFooter() {
    return footer()
        .bg(Tokens.SURFACE_SUBTLE)
        .mt(auto())
        .pt(rem(2))
        .pb(rem(2))
        .px(rem(1.5))
        .children(
            div()
                .maxInlineSize(px(1140))
                .mx(auto())
                .grid()
                .gridColumns(
                    TrackList.autoFit(rem(12)))
                .gap(rem(1.5))
                .children(
                    footerCol(
                        "Docs",
                        Links.local(Catalog.href(Catalog.GETTING_STARTED), "Getting Started"),
                        Links.local(Catalog.href("/usage"), "Usage Guide"),
                        Links.local(
                            Catalog.href("/tutorials/essentials/part-1-overview-concepts"),
                            "Tutorial"),
                        Links.local(Catalog.href("/faq"), "FAQ"),
                        Links.local(Catalog.href("/api/api-reference"), "API Reference")),
                    footerCol(
                        "Libraries",
                        Links.local("/", "Redux"),
                        Links.local(
                            Catalog.href("/toolkit/introduction/getting-started"), "Redux Toolkit"),
                        Links.local(
                            Catalog.href("/react-redux/introduction/getting-started"),
                            "React Redux"),
                        Links.local(
                            Catalog.href("/reselect/introduction/getting-started"), "Reselect")),
                    footerCol(
                        "Community",
                        Links.external("https://discord.gg/0ZcbPKXt5bZ6au5t", "Reactiflux Discord"),
                        Links.external(
                            "https://stackoverflow.com/questions/tagged/redux", "Stack Overflow"),
                        Links.local(
                            Catalog.href(Catalog.GETTING_STARTED) + "#help-and-discussion",
                            "Feedback")),
                    footerCol(
                        "More",
                        Links.external("https://github.com/reduxjs/redux", "GitHub"),
                        a("https://www.netlify.com")
                            .child(
                                Image.of("/img/netlify.svg", "Deployed by Netlify")
                                    .dimensions(114, 51)))),
            div()
                .mt(rem(1.5))
                .flex()
                .flexCol()
                .itemsCenter()
                .gap(rem(0.5))
                .children(
                    a("https://redux.js.org/")
                        .child(
                            Image.of("/img/redux.svg", "Redux Logo")
                                .dimensions(50, 50)
                                .inlineSize(px(50))
                                .blockSize(px(50))),
                    div()
                        .textAlign(TextAlign.CENTER)
                        .textColor(Tokens.TEXT_PRIMARY)
                        .text(
                            "Copyright © 2015–2026 Dan Abramov and the Redux documentation authors.")));
  }

  private static TagElement footerCol(String title, Content... links) {
    var list = ul().listStyleNone().p(zero()).m(zero());
    for (var link : links) {
      list.child(li(link).py(rem(0.2)).textColor(Tokens.TEXT_MUTED));
    }
    return div()
        .children(
            div().fontWeight(700).mb(rem(0.5)).text(title),
            list);
  }

  static TagElement pillLink(String href, String label) {
    return a(href, label)
        .inlineFlex()
        .itemsCenter()
        .justifyCenter()
        .px(rem(2))
        .fontSize(rem(1.125))
        .py(rem(0.5))
        .on(WIDTHS.only(Width.PHONE), s -> s
            .px(px(30)).py(px(7.5)).fontSize(px(16.875)))
        .rounded(px(4))
        .bg(Tokens.SURFACE_SUBTLE)
        .textColor(Tokens.TEXT_PRIMARY)
        .fontWeight(700)
        .textDecorationNone()
        .shadow(Shadow.drop(px(1), px(2), Tokens.BORDER_SUBTLE));
  }
}
