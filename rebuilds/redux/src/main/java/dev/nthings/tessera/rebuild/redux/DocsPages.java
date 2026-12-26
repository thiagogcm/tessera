package dev.nthings.tessera.rebuild.redux;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.article;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.core.Elements.p;

import dev.nthings.tessera.components.Breadcrumbs;
import dev.nthings.tessera.components.Link;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssContent;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.GridTrack;
import dev.nthings.tessera.css.NamedTracks;
import dev.nthings.tessera.css.Overflow;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.TrackList;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.components.TableOfContents;
import dev.nthings.tessera.markdown.Markdown;
import java.util.List;

final class DocsPages {
  private DocsPages() {}

  static DocumentContent gettingStarted(DocumentContent pager) {
    var markdown =
        Markdown.of()
            .withHeadingPermalinks()
            .withUrlResolver(MarkdownLinks::resolve);
    var page = markdown.parse("getting-started.md", Resources.text("/content/getting-started.md"));
    return layout(Catalog.BY_PATH.get(Catalog.GETTING_STARTED), page.body(), true, pager);
  }

  static DocumentContent stub(Catalog.Page page, DocumentContent pager) {
    var body =
        DocumentElement.of(div())
            .child(
                p(
                    "This rebuild includes the Redux homepage and Getting Started page in full. "
                        + "The rest of the documentation stays on the live site."))
            .child(
                p()
                    .child(
                        a(Catalog.LIVE + Catalog.href(page.path()).replaceAll("/$", ""), "Read this page on redux.js.org")
                            .textColor(Tokens.ACCENT_TEXT)));
    return layout(page, body, false, pager);
  }

  static DocumentContent library(Catalog.Page page) {
    return DocumentElement.of(
            Elements.main()
                .maxInlineSize(CssLength.px(1140))
                .mx(CssLength.auto())
                .px(CssLength.rem(1))
                .py(CssLength.rem(2)))
        .child(h1(page.heading()))
        .child(p("This rebuild covers the Redux homepage and Getting Started docs page."))
        .child(
            p()
                .child(
                    a(Catalog.LIVE + page.path(), "Open " + page.heading() + " on redux.js.org")
                        .textColor(Tokens.ACCENT_TEXT)));
  }

  private static DocumentContent layout(Catalog.Page page, DocumentContent articleBody, boolean full, DocumentContent pager) {
    var desktop = Chrome.PAGE.atLeast(CssLength.px(997));
    var columns = NamedTracks.of("navigation", CssLength.px(300))
        .then("article", GridTrack.flexible())
        .then("outline", CssLength.pct(19.8));
    var crumbs = breadcrumbs(page);
    var article =
        DocumentElement.of(
                article()
                    .on(desktop, s -> s.gridColumn(columns.track("article")))
                    .minInlineSize(CssLength.zero())
                    .px(CssLength.rem(1))
                    .py(CssLength.rem(1))
                    .on(Chrome.PAGE.below(CssLength.px(997)), s -> s.fontSize(CssLength.px(15)).px(CssLength.px(15))))
            .child(crumbs);
    if (full) {
      article.child(DocumentElement.of(div()
              .on(desktop, s -> s.hidden())
              .bg(Tokens.SURFACE_SUBTLE).rounded(CssLength.px(6))
              .my(CssLength.rem(0.75)).px(CssLength.rem(0.75)))
          .child(TableOfContents.of("On this page").levels(2, 4).scopeId("mobile-toc")
              .initiallyCollapsed()
              .scopeStyles(scope -> scope
                  .select(":scope .toc-collapsible-wrapper", s -> s.border(Border.none()).ps(CssLength.zero()))
                  .select(":scope .toc-summary", s -> s.fontSize(CssLength.em(1)).fontWeight(400)
                      .textColor(Tokens.TEXT_PRIMARY).px(CssLength.zero()).py(CssLength.px(4))))));
    }
    article
            .child(h1(page.heading()).typography(ReduxTheme.TITLE)
                .mt(CssLength.rem(1.125)).mb(CssLength.rem(1.5))
                .on(Chrome.PAGE.below(CssLength.px(997)), s -> s.fontSize(CssLength.px(30))
                    .mt(CssLength.rem(1.25)).mb(CssLength.px(22.5))))
            .child(articleBody);
    if (full) {
      article
          .child(
              div()
                  .mt(CssLength.rem(2))
                  .flex()
                  .justifyBetween()
                  .textColor(Tokens.TEXT_MUTED)
                  .fontSize(CssLength.rem(0.875))
                  .children(
                      a(
                              "https://github.com/reduxjs/redux/edit/master/docs/introduction/GettingStarted.md",
                              "Edit this page")
                          .textColor(Tokens.ACCENT_TEXT),
                      div().text("Last updated on Sep 23, 2026")));
    }
    article.child(pager);

    var toc =
        DocumentElement.of(
                div().sticky().insetBlockStart(Chrome.NAV).p(CssLength.rem(1))
                    .on(desktop, s -> s.gridColumn(columns.track("outline")))
                    .on(Chrome.PAGE.below(CssLength.px(997)), s -> s.hidden()))
            .child(full ? TableOfContents.of("Page outline").levels(2, 4).scopeId("docs-toc") : div());

    return DocumentElement.of(
            Elements.main()
                .grid().itemsStart()
                .gridColumns(columns)
                .on(
                    Chrome.PAGE.below(CssLength.px(997)),
                    s -> s.gridColumns(TrackList.of(GridTrack.flexible()))))
        .child(
            div()
                .on(desktop, s -> s.gridColumn(columns.track("navigation")))
                .on(Chrome.PAGE.below(CssLength.px(997)), s -> s.hidden())
                .sticky()
                .insetBlockStart(Chrome.NAV)
                .blockSize(CssLength.dvh(100).minus(Chrome.NAV))
                .overflowY(Overflow.AUTO)
                .borderInlineEnd(
                    Border.hairline(Tokens.BORDER_SUBTLE))
                .child(Sidebar.docsNav(page.path())))
        .child(article)
        .child(toc);
  }

  private static Breadcrumbs breadcrumbs(Catalog.Page page) {
    var category = categoryLabel(page.path());
    return Breadcrumbs.of(
            List.of(
                new Link("/", "Home"),
                new Link(Catalog.href(categoryHref(page.path())), category),
                new Link(Catalog.href(page.path()), page.navLabel())))
        .label("Breadcrumbs")
        .scopeStyles(scope -> scope
            .select(":scope ol", s -> s.fontSize(CssLength.em(0.8)).gap(CssLength.em(0.75))
                .minBlockSize(CssLength.em(2.5)))
            .select(":scope li + li::before", s -> s.content(CssContent.decorative("›")))
            .select(":scope a[aria-current]", s -> s.bg(Tokens.SURFACE_SUBTLE)
                .textColor(Tokens.ACCENT_TEXT).fontWeight(400).rounded(Tokens.RADIUS_FULL)
                .px(CssLength.em(0.75)).py(CssLength.em(0.4))));
  }

  private static String categoryLabel(String path) {
    for (var node : Catalog.SIDEBAR) {
      if (node instanceof Catalog.Node.Category category && category.contains(path)) {
        return category.label();
      }
    }
    return "Docs";
  }

  private static String categoryHref(String path) {
    for (var node : Catalog.SIDEBAR) {
      if (node instanceof Catalog.Node.Category category && category.contains(path)) {
        return category.href();
      }
    }
    return Catalog.GETTING_STARTED;
  }
}
