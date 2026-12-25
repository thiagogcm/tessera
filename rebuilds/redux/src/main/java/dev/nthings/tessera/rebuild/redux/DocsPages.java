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
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.GridTrack;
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
    var crumbs = breadcrumbs(page);
    var article =
        DocumentElement.of(
                article()
                    .minInlineSize(CssLength.zero())
                    .px(CssLength.rem(1))
                    .py(CssLength.rem(1))
                    .on(Chrome.PAGE.below(CssLength.px(997)), s -> s.fontSize(CssLength.px(15))))
            .child(crumbs);
    if (full) {
      article.child(DocumentElement.of(Elements.details()
              .on(Chrome.PAGE.atLeast(CssLength.px(997)), s -> s.hidden())
              .bg(Tokens.SURFACE_SUBTLE).rounded(CssLength.px(6))
              .my(CssLength.rem(0.75)).px(CssLength.rem(0.75)).py(CssLength.px(4))
              .child(Elements.summary("On this page")))
          .child(TableOfContents.of("Contents").levels(2, 4).scopeId("mobile-toc")));
    }
    article
            .child(h1(page.heading()).fontSize(CssLength.rem(3)).lineHeight(1.25)
                .mt(CssLength.rem(0.75)).mb(CssLength.rem(1.5))
                .on(Chrome.PAGE.below(CssLength.px(997)), s -> s.fontSize(CssLength.px(30))))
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
                    .on(Chrome.PAGE.below(CssLength.px(997)), s -> s.hidden()))
            .child(full ? TableOfContents.of("On this page").levels(2, 4).scopeId("docs-toc") : div());

    return DocumentElement.of(
            Elements.main()
                .grid().itemsStart()
                .gridColumns(
                    TrackList.of(
                        CssLength.px(300), GridTrack.flexible(), CssLength.px(280)))
                .on(
                    Chrome.PAGE.below(CssLength.px(997)),
                    s -> s.gridColumns(TrackList.of(GridTrack.flexible()))))
        .child(
            div()
                .on(Chrome.PAGE.below(CssLength.px(997)), s -> s.hidden())
                .sticky()
                .insetBlockStart(Chrome.NAV)
                .blockSize(CssLength.dvh(100).minus(Chrome.NAV))
                .overflowY(Overflow.AUTO)
                .borderInlineEnd(
                    dev.nthings.tessera.css.Border.hairline(Tokens.BORDER_SUBTLE))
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
        .label("Breadcrumbs");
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
