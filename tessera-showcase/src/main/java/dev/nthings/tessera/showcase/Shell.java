package dev.nthings.tessera.showcase;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.footer;
import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.core.Elements.section;

import dev.nthings.tessera.components.Breadcrumbs;
import dev.nthings.tessera.components.ColorSchemeToggle;
import dev.nthings.tessera.components.DescriptionList;
import dev.nthings.tessera.components.DocPager;
import dev.nthings.tessera.components.Drawer;
import dev.nthings.tessera.components.Dropdown;
import dev.nthings.tessera.components.Link;
import dev.nthings.tessera.components.NavTabs;
import dev.nthings.tessera.components.ScrollProgressBar;
import dev.nthings.tessera.components.SearchPalette;
import dev.nthings.tessera.components.StickyHeader;
import dev.nthings.tessera.core.BuiltinCommand;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Layout;
import dev.nthings.tessera.css.Overflow;
import dev.nthings.tessera.css.StyleBlock;
import dev.nthings.tessera.css.TextWrap;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.TransitionKey;
import dev.nthings.tessera.css.WhiteSpace;
import dev.nthings.tessera.document.DocumentComponent;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.Documents;
import java.util.List;

/// Chrome shared by every route: header, search, quick actions, inspector, heading, pager and
/// footer.
record Shell(List<Page> pages, Page page) implements DocumentComponent {

  /// The page column, which the header, content and footer share.
  private static final StyleBlock COLUMN =
      Layout.center(CssLength.rem(76))
          .andThen(
              s -> s.px(CssLength.fluid(CssLength.rem(1), CssLength.cqi(3), CssLength.rem(2))));

  @Override
  public DocumentContent expand(DocumentContext context) {
    var inspector = inspector();
    var search = search();
    var main =
        DocumentElement.of(
            Elements.main()
                .styles(COLUMN)
                .styles(Layout.stack(CssLength.rem(2.5)))
                .py(CssLength.rem(2))
                .child(heading()),
            page.body(),
            pager());
    return DocumentElement.of(
        div()
            .overflowAnchorNone()
            .children(
                ScrollProgressBar.of(),
                header(
                    search.triggerButton(),
                    quickActions(inspector),
                    inspector.triggerButton("Inspector"),
                    ColorSchemeToggle.of().animated())),
        main,
        footer()
            .styles(COLUMN)
            .py(CssLength.rem(2))
            .borderBlockStart(Border.hairline(Tokens.BORDER_SUBTLE))
            .textColor(Tokens.TEXT_MUTED)
            .fontSize(CssLength.rem(0.875))
            .text(
                "Compiled by Tessera on JDK 25 into static HTML and CSS for the latest Chromium"
                    + " and Firefox. Behaviors ship automatically; controls use native HTML and"
                    + " CSS."),
        // The dialogs sit outside the header's content model; their triggers stay in it.
        Documents.deferred(inspector, 20),
        Documents.deferred(search, 30));
  }

  private StickyHeader header(IntoElement... actions) {
    var brand =
        Elements.a("/")
            .textColor(Tokens.TEXT_PRIMARY)
            .textDecorationNone()
            .fontWeight(700)
            .fontSize(CssLength.rem(1.0625))
            .whiteSpace(WhiteSpace.NOWRAP)
            .transitionKey(TransitionKey.of("site-brand", "brand-morph"))
            .text("Tessera");
    var nav =
        NavTabs.of("Primary navigation", pages.stream().map(Shell::link).toList())
            .scopeId("primary-nav")
            .active(page.path());
    return StickyHeader.of(
            div()
                .styles(COLUMN)
                .styles(Layout.stack(CssLength.rem(0.25)))
                .py(CssLength.rem(0.5))
                .children(
                    div()
                        .styles(Layout.cluster(CssLength.rem(0.75)))
                        .justifyBetween()
                        .children(
                            brand,
                            div().styles(Layout.cluster(CssLength.rem(0.5))).children(actions)),
                    div().overflowX(Overflow.AUTO).child(nav)))
        .scopeId("site-header");
  }

  /// The search palette, with every page and every demo on it.
  private SearchPalette search() {
    var search =
        SearchPalette.of()
            .scopeId("search")
            .placeholder("Search components and pages...")
            .triggerLabel("Search");
    for (var target : pages) {
      search.item(
          "Pages",
          SearchPalette.Item.of(target.path(), target.navLabel())
              .withDescription(target.summary()));
      for (var demo : target.demos()) {
        search.item(target.navLabel(), target.sectionHref(demo), demo.title());
      }
    }
    return search;
  }

  private Dropdown quickActions(Drawer inspector) {
    var menu = Dropdown.of("Pages").scopeId("quick-actions");
    for (var target : pages) {
      menu.item(Dropdown.Item.link(target.path(), target.navLabel()));
    }
    return menu.separator()
        .item(
            Dropdown.Item.command(
                "open-inspector",
                inspector.dialogRef(),
                BuiltinCommand.SHOW_MODAL,
                "Open inspector"));
  }

  private static Drawer inspector() {
    return Drawer.of("Compiler & Cascade Inspector")
        .scopeId("inspector")
        .description("What every page compiles to")
        .body(
            DescriptionList.of()
                .term("Cascade", "@layer reset, base, theme, components, utilities")
                .term("Isolation", "@scope ([data-scope]) to (:scope [data-scope] > *)")
                .term("Top layer", "<dialog>, [popover], @starting-style")
                .term(
                    "JavaScript", "Search includes its module; native controls use HTML and CSS"));
  }

  private TagElement heading() {
    return section()
        .styles(Layout.stack(CssLength.rem(0.5)))
        .onlyIf(
            page != pages.getFirst(),
            s -> s.child(Breadcrumbs.of(List.of(new Link("/", "Tessera"), link(page)))))
        .children(
            h1().fontSize(
                    CssLength.fluid(CssLength.rem(1.75), CssLength.cqi(4), CssLength.rem(2.6)))
                .textWrap(TextWrap.BALANCE)
                .text(page.title()),
            p().textColor(Tokens.TEXT_MUTED)
                .fontSize(CssLength.rem(1.125))
                .maxInlineSize(CssLength.ch(75))
                .textWrap(TextWrap.PRETTY)
                .text(page.summary()));
  }

  private DocPager pager() {
    var index = pages.indexOf(page);
    return DocPager.of()
        .onlyIf(index > 0, pager -> pager.previous(link(pages.get(index - 1))))
        .onlyIf(index < pages.size() - 1, pager -> pager.next(link(pages.get(index + 1))));
  }

  private static Link link(Page target) {
    return new Link(target.path(), target.navLabel());
  }
}
