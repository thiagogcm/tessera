package dev.nthings.tessera.rebuild.redux;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.footer;
import static dev.nthings.tessera.core.Elements.li;
import static dev.nthings.tessera.core.Elements.nav;
import static dev.nthings.tessera.core.Elements.span;
import static dev.nthings.tessera.core.Elements.ul;

import dev.nthings.tessera.site.SiteNavigation;
import dev.nthings.tessera.site.SiteRoute;
import dev.nthings.tessera.components.Button;
import dev.nthings.tessera.components.ColorSchemeToggle;
import dev.nthings.tessera.components.Drawer;
import dev.nthings.tessera.components.Dropdown;
import dev.nthings.tessera.components.Icon;
import dev.nthings.tessera.components.Image;
import dev.nthings.tessera.components.StickyHeader;
import dev.nthings.tessera.core.BuiltinCommand;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.Breakpoints;
import dev.nthings.tessera.css.Container;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Cursor;
import dev.nthings.tessera.css.Overflow;
import dev.nthings.tessera.css.Shadow;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.TextAlign;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.document.DocumentComponent;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.document.PageAddress;
import java.util.ArrayList;
import java.util.List;

record Chrome(List<SiteRoute> routes, DocumentContent body) implements DocumentComponent {
  static final Container PAGE = Container.named("redux-page", Container.Type.INLINE_SIZE);
  enum Width { PHONE, DESKTOP, FULL_NAV }

  static final Breakpoints<Width> WIDTHS = Breakpoints.of(PAGE, Width.PHONE)
      .at(CssLength.px(997), Width.DESKTOP)
      .at(CssLength.px(1160), Width.FULL_NAV);

  static final CssLength NAV = CssLength.rem(3.75);

  @Override
  public DocumentContent expand(DocumentContext context) {
    var here = context.address().orElseThrow();
    var search =
        SiteNavigation.searchPalette(routes, "Docs")
            .scopeId("redux-search")
            .placeholder("Search docs")
            .triggerLabel("Search")
            .index("/search-index.json");
    var menu = Drawer.of("Redux").scopeId("site-menu").side(Drawer.Side.INLINE_START);
    menu.body(drawerBody(here));

    var header =
        StickyHeader.of(
                div()
                    .px(CssLength.rem(1))
                    .minBlockSize(NAV)
                    .flex()
                    .itemsCenter()
                    .justifyBetween()
                    .gap(CssLength.rem(0.75))
                    .on(WIDTHS.only(Width.PHONE), s -> s.minBlockSize(CssLength.px(55)).ps(CssLength.px(9)))
                    .children(
                        div()
                            .flex()
                            .itemsCenter()
                            .gap(CssLength.rem(0.75))
                            .on(WIDTHS.only(Width.PHONE), s -> s.gap(CssLength.px(5)))
                            .children(
                                div()
                                    .on(WIDTHS.only(Width.FULL_NAV), s -> s.hidden())
                                    .child(Button.icon("Toggle navigation bar", FeatureIcons.menu())
                                        .command(menu.dialogRef(), BuiltinCommand.SHOW_MODAL).toTagElement()
                                        .fontSize(CssLength.px(20))),
                                brand(),
                                div().on(WIDTHS.below(Width.FULL_NAV), s -> s.hidden())
                                    .child(libraries("library-switcher"))),
                        div()
                            .flex()
                            .itemsCenter()
                            .ms(CssLength.auto())
                            .gap(CssLength.rem(0.15))
                            .on(WIDTHS.below(Width.FULL_NAV), s -> s.hidden())
                            .children(desktopLinks(here)),
                        div()
                            .flex()
                            .itemsCenter()
                            .gap(CssLength.rem(0.35))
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

    return DocumentElement.of(
            div()
                .container(PAGE)
                .minBlockSize(CssLength.dvh(100))
                .flex()
                .flexCol()
                .bg(Tokens.SURFACE_CANVAS)
                .textColor(Tokens.TEXT_PRIMARY)
                .children(skipLink(), header))
        .child(body)
        .child(siteFooter())
        .child(Documents.deferred(menu, 10))
        .child(Documents.deferred(search, 20));
  }

  private static TagElement skipLink() {
    return a("#content", "Skip to content")
        .fixed().insetInlineStart(CssLength.rem(1)).insetBlockStart(CssLength.rem(-8))
        .zIndex(100).px(CssLength.rem(1)).py(CssLength.rem(.5))
        .bg(Tokens.SURFACE_CANVAS).textColor(Tokens.TEXT_PRIMARY)
        .on(State.FOCUS_VISIBLE, s -> s.insetBlockStart(CssLength.rem(1)).focusRing(Tokens.ACCENT_TEXT));
  }

  static TagElement content(TagElement target) {
    return target.id(ElementRef.page("content")).tabIndex(-1).scrollMarginBlockStart(NAV);
  }

  private static Dropdown libraries(String id) {
    return Dropdown.of("Library: Redux")
            .scopeId(id)
            .unstyled()
            .triggerContent(label -> span().inlineFlex().itemsCenter().gap(CssLength.rem(0.4))
                .children(span(label), Icon.stroked(14, Icon.path("M5 9l7 7 7-7"))))
            .scopeStyles(scope -> scope
                .part(Dropdown.TRIGGER, trigger -> trigger
                    .bg(CssColor.transparent()).border(Border.none())
                    .textColor(Tokens.TEXT_PRIMARY).fontSize(CssLength.rem(1)).fontWeight(500)
                    .px(CssLength.rem(0.5)).py(CssLength.rem(0.6)).cursor(Cursor.POINTER)
                    .on(State.anyOf(State.HOVER, State.FOCUS_VISIBLE), hover -> hover.textColor(Tokens.ACCENT_TEXT))
                    .on(State.FOCUS_VISIBLE, focus -> focus.focusRing(Tokens.ACCENT_PRIMARY)))
                .part(Dropdown.PANEL, panel -> panel
                    .bg(Tokens.SURFACE_CARD).p(CssLength.rem(0.5))
                    .minInlineSize(CssLength.rem(12)).mt(CssLength.rem(0.25))
                    .border(Border.hairline(Tokens.BORDER_SUBTLE)).rounded(Tokens.RADIUS_MD)
                    .shadow(Shadow.drop(CssLength.px(6), CssLength.px(18), CssColor.srgb(0, 0.15))))
                .part(Dropdown.ITEM, item -> item
                    .block().textColor(Tokens.TEXT_PRIMARY).textDecorationNone()
                    .px(CssLength.rem(0.75)).py(CssLength.rem(0.45)).rounded(Tokens.RADIUS_MD)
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
        .gap(CssLength.rem(0.5))
        .textDecorationNone()
        .textColor(Tokens.TEXT_PRIMARY)
        .children(
            Image.of("/img/redux.svg", "")
                .dimensions(32, 32).toTagElement().ariaHidden(true)
                .inlineSize(CssLength.px(32)).blockSize(CssLength.px(32)),
            span("Redux").fontWeight(700).fontSize(CssLength.rem(1.05))
                .on(WIDTHS.only(Width.PHONE), s -> s.fontSize(CssLength.px(15)).ms(CssLength.px(7))));
  }

  private static List<IntoElement> desktopLinks(PageAddress here) {
    var links = new ArrayList<IntoElement>();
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
    var list = ul().listStyleNone().p(CssLength.zero()).m(CssLength.zero()).flex().flexCol();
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
        .mt(CssLength.auto())
        .pt(CssLength.rem(2))
        .pb(CssLength.rem(2))
        .px(CssLength.rem(1.5))
        .children(
            div()
                .maxInlineSize(CssLength.px(1140))
                .mx(CssLength.auto())
                .grid()
                .gridColumns(
                    dev.nthings.tessera.css.TrackList.autoFit(CssLength.rem(12)))
                .gap(CssLength.rem(1.5))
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
                .mt(CssLength.rem(1.5))
                .flex()
                .flexCol()
                .itemsCenter()
                .gap(CssLength.rem(0.5))
                .children(
                    a("https://redux.js.org/")
                        .child(
                            Image.of("/img/redux.svg", "Redux Logo")
                                .dimensions(50, 50)
                                .inlineSize(CssLength.px(50))
                                .blockSize(CssLength.px(50))),
                    div()
                        .textAlign(TextAlign.CENTER)
                        .textColor(Tokens.TEXT_PRIMARY)
                        .text(
                            "Copyright © 2015–2026 Dan Abramov and the Redux documentation authors.")));
  }

  private static TagElement footerCol(String title, IntoElement... links) {
    var list = ul().listStyleNone().p(CssLength.zero()).m(CssLength.zero());
    for (var link : links) {
      list.child(li(link).py(CssLength.rem(0.2)).textColor(Tokens.TEXT_MUTED));
    }
    return div()
        .children(
            div().fontWeight(700).mb(CssLength.rem(0.5)).text(title),
            list);
  }

  static TagElement pillLink(String href, String label) {
    return a(href, label)
        .inlineFlex()
        .itemsCenter()
        .justifyCenter()
        .px(CssLength.rem(2))
        .fontSize(CssLength.rem(1.125))
        .py(CssLength.rem(0.5))
        .on(WIDTHS.only(Width.PHONE), s -> s
            .px(CssLength.px(30)).py(CssLength.px(7.5)).fontSize(CssLength.px(16.875)))
        .rounded(CssLength.px(4))
        .bg(Tokens.SURFACE_SUBTLE)
        .textColor(Tokens.TEXT_PRIMARY)
        .fontWeight(700)
        .textDecorationNone()
        .shadow(Shadow.drop(CssLength.px(1), CssLength.px(2), Tokens.BORDER_SUBTLE));
  }
}
