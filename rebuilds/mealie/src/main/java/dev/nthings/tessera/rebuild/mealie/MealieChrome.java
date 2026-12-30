package dev.nthings.tessera.rebuild.mealie;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.aside;
import static dev.nthings.tessera.core.Elements.details;
import static dev.nthings.tessera.core.Elements.dialog;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.footer;
import static dev.nthings.tessera.core.Elements.header;
import static dev.nthings.tessera.core.Elements.nav;
import static dev.nthings.tessera.core.Elements.span;
import static dev.nthings.tessera.core.Elements.summary;

import dev.nthings.tessera.components.Button;
import dev.nthings.tessera.components.ColorSchemeToggle;
import dev.nthings.tessera.components.Icon;
import dev.nthings.tessera.components.SearchPalette;
import dev.nthings.tessera.core.AriaCurrent;
import dev.nthings.tessera.core.BuiltinCommand;
import dev.nthings.tessera.core.ClosedBy;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Animation;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.Container;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssFilter;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Cursor;
import dev.nthings.tessera.css.Keyframes;
import dev.nthings.tessera.css.Overflow;
import dev.nthings.tessera.css.ScrollTimeline;
import dev.nthings.tessera.css.Shadow;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.StyleBlock;
import dev.nthings.tessera.css.TimelineAxis;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.document.DocumentComponent;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.document.PageAddress;
import java.util.List;

/// Shared Mealie chrome: announcement bar, orange header, tabs, search, theme toggle, and footer.
record MealieChrome(boolean docsPage, DocumentContent body)
    implements DocumentComponent {

  private static final Container CHROME = Container.named("mealie-chrome", Container.Type.INLINE_SIZE);

  @Override
  public DocumentContent expand(DocumentContext context) {
    var route = context.address().orElseThrow();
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
    var navDialog = ElementRef.page("mealie-nav");
    var drawer = mobileDrawer(route, navDialog);

    var chrome =
        DocumentElement.of(
                div()
                    .container(CHROME)
                    .bg(MealieUi.canvas())
                    .textColor(Tokens.TEXT_PRIMARY)
                    .child(skipLink())
                    .child(banner())
                    .child(topBar(search, navDialog))
                    .child(tabs(route)))
            .child(body)
            .child(docsPage ? docsFooter() : homeFooter());
    return DocumentElement.of(
        div(), chrome, Documents.deferred(search, 10), Documents.deferred(drawer, 20));
  }

  private static TagElement skipLink() {
    return a("#content", "Skip to content")
        .fixed().insetInlineStart(CssLength.rem(1)).insetBlockStart(CssLength.rem(-8))
        .zIndex(100).px(CssLength.rem(1)).py(CssLength.rem(.5))
        .bg(Tokens.SURFACE_CANVAS).textColor(Tokens.TEXT_PRIMARY)
        .on(State.FOCUS_VISIBLE, s -> s.insetBlockStart(CssLength.rem(1)).focusRing(Tokens.ACCENT_TEXT));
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
                        .fontSize(CssLength.px(14)).lineHeight(1.8)
                        .child(Icon.stroked(12, Icon.path("M9 4H4v16h16v-5M13 4h7v7M20 4L10 14"))
                            .ms(CssLength.px(4)).textColor(MealieTheme.ORANGE))
                        .textDecorationNone()
                        .on(State.anyOf(State.HOVER, State.FOCUS_VISIBLE),
                            s -> s.textColor(MealieTheme.ORANGE).underline())));
  }

  // Darken the orange behind the white glyphs to keep icon contrast above 3:1.
  private static final StyleBlock TOOL = s -> s
      .inlineSize(CssLength.px(40)).blockSize(CssLength.px(40))
      .fontSize(CssLength.px(18)).textColor(MealieTheme.WHITE)
      .border(Border.none()).rounded(Tokens.RADIUS_FULL)
      .bg(CssColor.srgb(0, 0.10)).cursor(Cursor.POINTER)
      .on(State.anyOf(State.HOVER, State.FOCUS_VISIBLE), h -> h.bg(CssColor.srgb(0, 0.2)))
      .on(State.FOCUS_VISIBLE, focus -> focus.focusRing(MealieTheme.ORANGE_DARK));

  private static TagElement topBar(SearchPalette search, ElementRef navDialog) {
    var menu =
        Button.icon("Navigation", MealieUi.menuIcon())
            .command(navDialog, BuiltinCommand.SHOW_MODAL).toTagElement().styles(TOOL);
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
                    div()
                        .on(CHROME.atLeast(CssLength.px(960)), s -> s.hidden())
                        .child(menu),
                    a("/")
                        .ariaLabel("Mealie")
                        .px(CssLength.px(8))
                        .py(CssLength.px(4))
                        .mx(CssLength.px(4))
                        .flex()
                        .itemsCenter()
                        .gap(CssLength.px(20))
                        .textColor(MealieTheme.WHITE)
                        .textDecorationNone()
                        .children(
                            div()
                                .on(CHROME.below(CssLength.px(960)), s -> s.hidden())
                                .child(MealieUi.logo()),
                            span().fontSize(CssLength.px(18)).fontWeight(700).text("Mealie")),
                    div().flexGrow(1),
                    ColorSchemeToggle.of()
                        .actionLabel(next -> switch (next) {
                          case SYSTEM -> "Use system theme";
                          case LIGHT -> "Switch to light theme";
                          case DARK -> "Switch to dark theme";
                        })
                        .unstyled()
                        .scopeStyles(scope -> scope.part(ColorSchemeToggle.CONTROL, control -> control
                            .inlineFlex().itemsCenter().justifyCenter()
                            .styles(TOOL))),
                    div()
                        .on(CHROME.atLeast(CssLength.px(960)), s -> s.hidden())
                        .child(
                            search
                                .triggerIcon().styles(TOOL)),
                    div()
                        .on(CHROME.below(CssLength.px(960)), s -> s.hidden())
                        .child(
                            search
                                .triggerButton()
                                .inlineSize(CssLength.px(178))
                                .blockSize(CssLength.px(32)).justifyStart().px(CssLength.px(10))
                                .rounded(CssLength.px(3))
                                .bg(CssColor.srgb(0x000000, 0.08))
                                .textColor(CssColor.srgb(0x221509))
                                .border(Border.none())
                                .fontWeight(400)),
                    sourceChip()));
  }

  private static TagElement sourceChip() {
    return a("https://github.com/mealie-recipes/mealie/")
        .attr("title", "Go to repository")
        .textColor(MealieTheme.WHITE)
        .textDecorationNone()
        .ms(CssLength.px(44))
        .me(CssLength.px(44))
        .flex()
        .itemsCenter()
        .gap(CssLength.px(8))
        .on(CHROME.below(CssLength.px(960)), s -> s.hidden())
        .children(
            MealieUi.gitMark(MealieTheme.WHITE),
            div()
                .flex()
                .flexCol()
                .children(
                    span().fontSize(CssLength.px(12)).text("mealie-recipes/mealie"),
                    sourceFacts(MealieTheme.WHITE)));
  }

  private static TagElement sourceFacts(CssColor color) {
    return div()
        .flex()
        .itemsCenter()
        .gap(CssLength.px(8))
        .mt(CssLength.px(2))
        .fontSize(CssLength.px(11))
        .textColor(color)
        .opacity(0.75)
        .children(
            fact(MealieUi.versionIcon(), "v3.33.0"),
            fact(MealieUi.starsIcon(), "14.3k"),
            fact(MealieUi.forksIcon(), "1.8k"));
  }

  private static TagElement fact(TagElement icon, String text) {
    return span().flex().itemsCenter().gap(CssLength.px(3)).children(icon, span().text(text));
  }

  private static TagElement tabs(PageAddress route) {
    var list = div().flex().gap(CssLength.px(24)).itemsCenter();
    for (var tab : MealieNav.tabs()) {
      var current = route.isCurrent(tab.href());
      var link =
          a(tab.href(), tab.label())
              .textColor(MealieTheme.WHITE)
              .fontSize(CssLength.px(14))
              .fontWeight(500)
              .textDecorationNone()
              .lineHeight(1.5).py(CssLength.px(12))
              .opacity(0.7)
              .on(State.anyOf(State.HOVER, State.FOCUS_VISIBLE, State.CURRENT), s -> s.opacity(1))
              .on(State.CURRENT, s -> s.borderBlockEnd(Border.solid(CssLength.px(2), MealieTheme.ORANGE_DARK)));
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

  static TagElement sidebar(PageAddress route) {
    var nav = nav().ariaLabel("Navigation").flex().flexCol().gap(CssLength.px(2));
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
        nav.child(navLink(item, route));
      }
    }
    return nav;
  }

  private static TagElement mobileDrawer(PageAddress route, ElementRef navDialog) {
    var ink = CssColor.lightDark(CssColor.srgb(0x000000, 0.87), CssColor.srgb(0xe2e4e9, 0.82));
    var glass =
        CssColor.lightDark(CssColor.srgb(0xffffff, 0.7), CssColor.srgb(0x0b0c0f, 0.54));
    var close =
        Elements.button()
            .attr("type", "button")
            .ariaLabel("Close")
            .command(navDialog, BuiltinCommand.CLOSE)
            .bg(CssColor.transparent())
            .border(Border.none())
            .textColor(ink)
            .p(CssLength.px(8))
            .cursor(Cursor.POINTER)
            .child(MealieUi.closeIcon());
    var menu = ScrollTimeline.named("drawer");
    var divider = Keyframes.named("drawer-divider")
        .start(s -> s.shadow(Shadow.inset(CssLength.px(-1), CssLength.zero(), CssColor.transparent())))
        .end(s -> s.shadow(Shadow.inset(CssLength.px(-1), CssLength.zero(), Tokens.BORDER_SUBTLE)));
    var brand =
        div()
            .animation(Animation.scrollProgress(divider, menu).range(0, 8).fill(Animation.Fill.BOTH))
            .flex()
            .itemsCenter()
            .gap(CssLength.px(4))
            .px(CssLength.px(8))
            .minBlockSize(CssLength.px(64))
            .children(
                close,
                a("/")
                    .flex()
                    .itemsCenter()
                    .gap(CssLength.px(12))
                    .textColor(ink)
                    .textDecorationNone()
                    .children(
                        MealieUi.logo(ink),
                        span().fontSize(CssLength.px(16)).fontWeight(700).text("Mealie")));
    var source =
        a("https://github.com/mealie-recipes/mealie/")
            .mx(CssLength.px(4))
            .mb(CssLength.px(12))
            .px(CssLength.px(12))
            .py(CssLength.px(8))
            .rounded(CssLength.px(8))
            .border(
                Border.hairline(
                    CssColor.lightDark(
                        CssColor.srgb(0x000000, 0.05), CssColor.srgb(0xffffff, 0.12))))
            .bg(CssColor.lightDark(CssColor.transparent(), CssColor.srgb(0xffffff, 0.04)))
            .textColor(ink)
            .textDecorationNone()
            .flex()
            .itemsCenter()
            .gap(CssLength.px(10))
            .on(
                State.anyOf(State.HOVER, State.FOCUS_VISIBLE),
                s ->
                    s.bg(
                        CssColor.lightDark(
                            CssColor.srgb(0x000000, 0.05), CssColor.srgb(0xffffff, 0.08))))
            .children(
                MealieUi.gitMark(ink),
                div()
                    .flex()
                    .flexCol()
                    .children(
                        span().fontSize(CssLength.px(13)).text("mealie-recipes/mealie"),
                        sourceFacts(ink)));
    var links = nav().ariaLabel("Site").flex().flexCol().px(CssLength.px(8)).pb(CssLength.px(16));
    links.child(navLink(new MealieNav.Item(MealieNav.HOME, "Home"), route).rounded(CssLength.px(8)));
    links.child(mobileGroup("Getting Started", MealieNav.gettingStarted(), route, true));
    for (var group : MealieNav.sidebarGroups()) {
      links.child(mobileGroup(group.title(), group.items(), route, true));
    }
    return dialog()
        .id(navDialog)
        .ariaLabel("Navigation")
        .closedBy(ClosedBy.ANY)
        .fixed()
        .insetInlineStart(CssLength.px(8))
        .insetBlockStart(CssLength.px(8))
        .insetBlockEnd(CssLength.px(8))
        .m(CssLength.zero())
        .p(CssLength.zero())
        .border(Border.none())
        .rounded(CssLength.px(16))
        .bg(glass)
        .backdropFilter(CssFilter.blur(CssLength.px(8)))
        .textColor(ink)
        .inlineSize(CssLength.px(242))
        .maxInlineSize(CssLength.dvw(85))
        .blockSize(CssLength.dvh(100).minus(CssLength.px(16)))
        .maxBlockSize(CssLength.dvh(100).minus(CssLength.px(16)))
        .overflow(Overflow.HIDDEN)
        .shadow(
            Shadow.drop(CssLength.px(4), CssLength.px(10), CssColor.srgb(0x000000, 0.2)),
            Shadow.drop(
                CssLength.zero(), CssLength.px(1), CssLength.zero(), CssColor.srgb(0x000000, 0.35)))
        .timelineScope(menu)
        .child(div()
            .flex()
            .flexCol()
            .blockSize(CssLength.pct(100))
            .child(brand)
            .child(div()
                .scrollTimeline(menu, TimelineAxis.BLOCK)
                .overflowY(Overflow.AUTO)
                .scrollbarColor(MealieTheme.ORANGE, CssColor.transparent())
                .children(source, links)));
  }

  private static TagElement mobileGroup(
      String title, List<MealieNav.Item> items, PageAddress route, boolean open) {
    var body = div().flex().flexCol();
    for (var item : items) {
      body.child(navLink(item, route).ps(CssLength.px(28)));
    }
    return details()
        .onlyIf(open, d -> d.boolAttr("open"))
        .children(
            summary()
                .flex()
                .itemsCenter()
                .justifyBetween()
                .px(CssLength.px(16))
                .py(CssLength.px(5))
                .minBlockSize(CssLength.px(32))
                .rounded(CssLength.px(8))
                .fontSize(CssLength.px(14))
                .cursor(Cursor.POINTER)
                .listStyleNone()
                .children(span().text(title), span().ariaHidden(true).text("˅")),
            body);
  }

  private static TagElement navLink(MealieNav.Item item, PageAddress route) {
    var current = route.isCurrent(item.href());
    var link =
        a(item.href(), item.label())
            .fontSize(CssLength.px(14))
            .textDecorationNone()
            .px(CssLength.px(16))
            .py(CssLength.px(5))
            .minBlockSize(CssLength.px(32))
            .rounded(CssLength.px(8))
            .textColor(CssColor.lightDark(
                CssColor.srgb(0x000000, 0.87), CssColor.srgb(0xffffff, 0.82)))
            .bg(CssColor.transparent())
            .fontWeight(400)
            .on(State.anyOf(State.HOVER, State.FOCUS_VISIBLE, State.CURRENT), s -> s.textColor(MealieTheme.ORANGE))
            .on(State.CURRENT, s -> s.bg(MealieTheme.ORANGE.mixTransparent(12)).fontWeight(500));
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
        .on(State.anyOf(State.HOVER, State.FOCUS_VISIBLE), s -> s.textColor(MealieTheme.ORANGE))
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
                        .on(State.anyOf(State.HOVER, State.FOCUS_VISIBLE), s -> s.underline())));
  }
}
