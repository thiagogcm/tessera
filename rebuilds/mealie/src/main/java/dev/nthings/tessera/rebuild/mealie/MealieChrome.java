package dev.nthings.tessera.rebuild.mealie;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.aside;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.footer;
import static dev.nthings.tessera.core.Elements.header;
import static dev.nthings.tessera.core.Elements.nav;
import static dev.nthings.tessera.core.Elements.span;

import dev.nthings.tessera.components.Button;
import dev.nthings.tessera.components.ColorSchemeToggle;
import dev.nthings.tessera.components.Drawer;
import dev.nthings.tessera.components.SearchPalette;
import dev.nthings.tessera.core.AriaCurrent;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.Container;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.document.DocumentComponent;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.Documents;
import java.util.ArrayList;
import java.util.List;

/// Shared Mealie chrome: announcement bar, orange header, tabs, search, theme toggle, and footer.
record MealieChrome(boolean docsPage, DocumentContent body)
    implements DocumentComponent {

  private static final Container CHROME = Container.named("mealie-chrome", Container.Type.INLINE_SIZE);

  @Override
  public DocumentContent expand(DocumentContext context) {
    var route = context.address().map(address -> address.routePath()).orElse("/");
    var search =
        SearchPalette.of()
            .scopeId("mealie-search")
            .index("/search-index.json")
            .placeholder("Search")
            .triggerLabel("Search")
            .item("Pages", "/", "Home")
            .item("Pages", MealieNav.INTRO, "Introduction")
            .item("Introduction", MealieNav.INTRO + "#key-features", "Key Features")
            .item("Introduction", MealieNav.INTRO + "#faq", "FAQ")
            .item("Introduction", MealieNav.INTRO + "#built-with", "Built With")
            .item("Introduction", MealieNav.INTRO + "#contributing", "Contributing");
    var drawer = Drawer.of("Navigation").scopeId("mealie-nav").side(Drawer.Side.INLINE_START);
    drawer.body(sidebar(route, true));

    var chrome =
        DocumentElement.of(
                div()
                    .container(CHROME)
                    .bg(MealieUi.canvas())
                    .textColor(Tokens.TEXT_PRIMARY)
                    .child(skipLink())
                    .child(banner())
                    .child(topBar(route, search, drawer))
                    .child(tabs(route)))
            .child(body)
            .child(docsPage ? docsFooter() : homeFooter());
    return DocumentElement.of(div())
        .child(chrome)
        .child(Documents.deferred(search, 10))
        .child(Documents.deferred(drawer, 20));
  }

  private static TagElement skipLink() {
    return a("#content", "Skip to content").visuallyHidden();
  }

  private static TagElement banner() {
    return aside()
        .ariaLabel("Announcement")
        .bg(MealieTheme.BANNER)
        .textColor(MealieTheme.WHITE)
        .child(
            div()
                .maxInlineSize(MealieTheme.GRID)
                .mx(CssLength.auto())
                .px(CssLength.px(16))
                .py(CssLength.px(12))
                .flex()
                .justifyCenter()
                .child(
                    MealieUi.external(
                            "https://recipinned.com",
                            "Looking for a hosted solution? Explore Recipinned from the creator of"
                                + " Mealie")
                        .textColor(MealieTheme.WHITE)
                        .fontWeight(700)
                        .fontSize(CssLength.px(14))
                        .textDecorationNone()
                        .on(State.HOVER, s -> s.textColor(MealieTheme.ORANGE).underline())));
  }

  private TagElement topBar(String route, SearchPalette search, Drawer drawer) {
    var menu =
        Button.icon("Navigation", MealieUi.menuIcon())
            .command(drawer.dialogRef(), dev.nthings.tessera.core.BuiltinCommand.SHOW_MODAL);
    return header()
        .bg(MealieTheme.ORANGE)
        .textColor(MealieTheme.WHITE)
        .child(
            div()
                .maxInlineSize(MealieTheme.GRID)
                .mx(CssLength.auto())
                .px(CssLength.px(8))
                .minBlockSize(CssLength.px(48))
                .flex()
                .itemsCenter()
                .gap(CssLength.px(4))
                .children(
                    a("/")
                        .ariaLabel("Mealie")
                        .p(CssLength.px(8))
                        .m(CssLength.px(4))
                        .flex()
                        .itemsCenter()
                        .gap(CssLength.px(10))
                        .textColor(MealieTheme.WHITE)
                        .textDecorationNone()
                        .children(
                            MealieUi.logo(),
                            span().fontSize(CssLength.px(20)).fontWeight(400).text("Mealie")),
                    div()
                        .on(CHROME.atLeast(CssLength.px(960)), s -> s.hidden())
                        .child(menu),
                    div().flexGrow(1),
                    ColorSchemeToggle.of(),
                    search.triggerButton(),
                    sourceChip()));
  }

  private static TagElement sourceChip() {
    return a("https://github.com/mealie-recipes/mealie/")
        .attr("title", "Go to repository")
        .textColor(MealieTheme.WHITE)
        .textDecorationNone()
        .ms(CssLength.px(12))
        .flex()
        .itemsCenter()
        .gap(CssLength.px(8))
        .on(CHROME.below(CssLength.px(960)), s -> s.hidden())
        .children(
            MealieUi.brandIcon("/assets/icons/git.svg", 24),
            div()
                .flex()
                .flexCol()
                .children(
                    span().fontSize(CssLength.px(12)).fontWeight(700).text("mealie-recipes/mealie"),
                    span().fontSize(CssLength.px(11)).opacity(0.8).text("v3.33.0  14.3k  1.8k")));
  }

  private static TagElement tabs(String route) {
    var list = div().flex().gap(CssLength.px(24)).itemsCenter();
    for (var tab : MealieNav.tabs()) {
      var current =
          tab.label().equals("Home") && (route.equals("/") || route.isEmpty())
              || tab.label().equals("Getting Started") && route.contains("/documentation/");
      var link =
          a(tab.href(), tab.label())
              .textColor(MealieTheme.WHITE)
              .fontSize(CssLength.px(14))
              .fontWeight(500)
              .textDecorationNone()
              .py(CssLength.px(14))
              .opacity(current ? 1 : 0.7)
              .on(State.HOVER, s -> s.opacity(1));
      if (current) {
        link.ariaCurrent(AriaCurrent.PAGE);
      }
      list.child(link);
    }
    return nav()
        .ariaLabel("Tabs")
        .bg(MealieTheme.ORANGE)
        .on(CHROME.below(CssLength.px(960)), s -> s.hidden())
        .child(div().maxInlineSize(MealieTheme.GRID).mx(CssLength.auto()).px(CssLength.px(16)).child(list));
  }

  static TagElement sidebar(String route, boolean inDrawer) {
    var nav = nav().ariaLabel("Navigation").flex().flexCol().gap(CssLength.px(2));
    if (!inDrawer) {
      nav.child(navLink(new MealieNav.Item(MealieNav.HOME, "Home"), route));
    }
    for (var item : MealieNav.gettingStarted()) {
      nav.child(navLink(item, route));
    }
    for (var group : MealieNav.sidebarGroups()) {
      nav.child(
          span()
              .fontWeight(700)
              .fontSize(CssLength.px(14))
              .px(CssLength.px(16))
              .py(CssLength.px(8))
              .text(group.title()));
      for (var item : group.items()) {
        nav.child(navLink(item, route).ps(CssLength.px(28)));
      }
    }
    return nav;
  }

  private static TagElement navLink(MealieNav.Item item, String route) {
    var current = MealieNav.current(item.href(), route);
    var link =
        a(item.href(), item.label())
            .fontSize(CssLength.px(14))
            .textDecorationNone()
            .px(CssLength.px(16))
            .py(CssLength.px(7))
            .rounded(CssLength.px(4))
            .textColor(current ? MealieTheme.ORANGE : Tokens.TEXT_PRIMARY)
            .bg(current ? MealieTheme.ORANGE.mixTransparent(10) : CssColor.transparent())
            .fontWeight(current ? 500 : 400)
            .on(State.HOVER, s -> s.textColor(MealieTheme.ORANGE));
    if (current) {
      link.ariaCurrent(AriaCurrent.PAGE);
    }
    return link;
  }

  private static TagElement homeFooter() {
    return footer()
        .child(
            div()
                .flex()
                .justifyCenter()
                .gap(CssLength.px(22))
                .py(CssLength.px(40))
                .children(
                    social("https://github.com/mealie-recipes/mealie", "/assets/icons/github-mark.svg", "github.com"),
                    social("https://bsky.app/profile/haykot.dev", "/assets/icons/bluesky.svg", "bsky.app"),
                    social("https://www.linkedin.com/in/hay-kot", "/assets/icons/linkedin.svg", "linkedin.com")));
  }

  private static TagElement social(String href, String icon, String title) {
    return a(href)
        .attr("title", title)
        .attr("target", "_blank")
        .attr("rel", "noopener")
        .textColor(Tokens.TEXT_MUTED)
        .on(State.HOVER, s -> s.textColor(MealieTheme.ORANGE))
        .child(MealieUi.brandIcon(icon, 32));
  }

  private static TagElement docsFooter() {
    return footer()
        .bg(MealieTheme.BANNER)
        .textColor(MealieTheme.WHITE)
        .child(
            div()
                .maxInlineSize(MealieTheme.GRID)
                .mx(CssLength.auto())
                .px(CssLength.px(16))
                .minBlockSize(CssLength.px(48))
                .flex()
                .itemsCenter()
                .gap(CssLength.px(6))
                .fontSize(CssLength.px(12))
                .children(
                    span().text("Made with"),
                    MealieUi.external("https://github.com/thiagogcm/tessera", "Tessera")
                        .textColor(CssColor.srgb(0xffffff, 0.7))
                        .textDecorationNone()
                        .on(State.HOVER, s -> s.underline())));
  }
}
