package dev.nthings.tessera.rebuild.redux;

import module java.base;
import module dev.nthings.tessera.compiler;
import module dev.nthings.tessera.markdown;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

final class DocsPages {
  private DocsPages() {}

  // A long example keeps a hint on the side with more code, even with overlay scrollbars.
  private static final Animation CODE_EDGES = codeEdges();

  private static Animation codeEdges() {
    var edge = Shadow.inset(zero(), px(10), px(-8), Tokens.TEXT_MUTED);
    var left = edge.offsetX(px(10));
    var right = edge.offsetX(px(-10));
    var hints = Keyframes.named("code-edges")
        .start(s -> s.shadow(right))
        .at(8, s -> s.shadow(right, left))
        .at(92, s -> s.shadow(right, left))
        .end(s -> s.shadow(edge, left));
    return Animation.ownScroll(hints).along(TimelineAxis.INLINE);
  }

  static Content gettingStarted() {
    var markdown =
        Markdown.of()
            .withOrigin(ContentOrigin.named("Redux documentation"))
            .withHeadingPermalinks()
            .withCode(fence -> {
              var block = CodeBlock.of(fence.code());
              if (!fence.language().isEmpty()) {
                block.language(fence.language());
              }
              block.scopeStyles(scope -> scope
                  .root(s -> s.my(em(1.25))
                      .on(Chrome.WIDTHS.only(Chrome.Width.PHONE), phone -> phone.my(em(1))))
                  .part(CodeBlock.HEADER, s -> s.hidden())
                  .part(CodeBlock.PRE, s -> s.animation(CODE_EDGES).fontSize(em(0.875))
                      .py(em(1.125)).lineHeight(1.58)));
              return CodeControls.of(block).separateToolbar().wrapButton().copyButton();
            })
            .withUrlResolver(MarkdownLinks::resolve);
    try {
      var page = markdown.parse(ReduxSite.RESOURCES.resolve("content/getting-started.md"));
      return layout(Catalog.BY_PATH.get(Catalog.GETTING_STARTED), page.body(), true);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  static Content stub(Catalog.Page page) {
    return layout(page, div(
        p("This rebuild includes the Redux homepage and Getting Started page in full. "
            + "The rest of the documentation stays on the live site."),
        p(Links.accent(Catalog.LIVE + Catalog.href(page.path()).replaceAll("/$", ""),
            "Read this page on redux.js.org"))), false);
  }

  static Content library(Catalog.Page page) {
    return Chrome.content(main())
        .maxInlineSize(px(1140))
        .mx(auto())
        .px(rem(1))
        .py(rem(2))
        .children(
            h1(page.heading()),
            p("This rebuild covers the Redux homepage and Getting Started docs page."),
            p(Links.accent(Catalog.LIVE + page.path(), "Open " + page.heading() + " on redux.js.org")));
  }

  private static DocPager pager(Catalog.Page page) {
    var pager = DocPager.of();
    var index = Catalog.DOC_ORDER.indexOf(page);
    if (index > 0) {
      pager.previous(link(Catalog.DOC_ORDER.get(index - 1)));
    }
    if (index + 1 < Catalog.DOC_ORDER.size()) {
      pager.next(link(Catalog.DOC_ORDER.get(index + 1)));
    }
    return pager;
  }

  private static Link link(Catalog.Page page) {
    return new Link(Catalog.href(page.path()), page.navLabel());
  }

  private static Content layout(Catalog.Page page, Content articleBody, boolean full) {
    var desktop = Chrome.WIDTHS.atLeast(Chrome.Width.DESKTOP);
    var layout = ResponsiveGrid.of(Chrome.WIDTHS, width -> switch (width) {
      case PHONE -> GridTemplate.of("article").omit("navigation", "outline");
      case DESKTOP, FULL_NAV -> GridTemplate.of("navigation article outline")
          .columns(px(300), GridTrack.flexible(), pct(19.8));
    });
    var crumbs = breadcrumbs(page);
    var article =
        Chrome.content(article())
            .styles(layout.area("article"))
            .minInlineSize(zero())
            .px(rem(1))
            .py(rem(1))
            .on(Chrome.WIDTHS.only(Chrome.Width.PHONE), s -> s.fontSize(px(15)).p(px(15)))
            .child(crumbs);
    if (full) {
      article.child(div()
              .on(desktop, s -> s.hidden())
              .bg(Tokens.SURFACE_SUBTLE).rounded(px(6))
              .my(px(15)).px(px(12))
          .child(TableOfContents.of("On this page").levels(2, 4).scopeId("mobile-toc")
              .initiallyCollapsed()
              .scopeStyles(scope -> scope
                  .part(TableOfContents.DISCLOSURE, s -> s.border(Border.none()).ps(zero()))
                  .part(TableOfContents.SUMMARY, s -> s.fontSize(px(15)).fontWeight(400)
                      .textColor(Tokens.TEXT_PRIMARY).px(zero()).py(px(4))
                      .minBlockSize(px(32)).transition(Transition.controlFeedback())
                      .on(State.anyOf(State.HOVER, State.FOCUS_VISIBLE), h -> h.textColor(Tokens.ACCENT_TEXT))
                      .on(State.FOCUS_VISIBLE, focus -> focus.focusRing(Tokens.ACCENT_PRIMARY)))
                  .part(TableOfContents.CHEVRON, s -> s.transform(Transform.rotate(90))
                      .transition(Transition.of(CssDuration.ms(180), Easing.easeOut(),
                          Animatable.TRANSFORM).whenMotionSafe())
                      .inlineSize(px(20)).blockSize(px(20)))
                  .part(TableOfContents.OPEN_CHEVRON, s -> s.transform(Transform.rotate(270))))));
    }
    article
            .child(h1(page.heading()).typography(ReduxTheme.TITLE)
                .mt(rem(1)).mb(rem(1.5))
                .on(Chrome.WIDTHS.only(Chrome.Width.PHONE), s -> s.fontSize(px(30))
                    .mt(px(12)).mb(px(22.5))))
            .child(articleBody);
    if (full) {
      article
          .child(
              div()
                  .mt(rem(2))
                  .flex()
                  .justifyBetween()
                  .textColor(Tokens.TEXT_MUTED)
                  .fontSize(rem(0.875))
                  .children(
                      a(
                              "https://github.com/reduxjs/redux/edit/master/docs/introduction/GettingStarted.md",
                              "Edit this page")
                          .textColor(Tokens.ACCENT_TEXT),
                      div("Last updated on Sep 23, 2026")));
    }
    article.child(pager(page));

    var toc =
        div().sticky().insetBlockStart(Chrome.NAV).p(rem(1))
            .styles(layout.area("outline"))
            .child(full ? TableOfContents.of("Page outline").levels(2, 4).scopeId("docs-toc") : div());

    return main().styles(layout).itemsStart()
        .children(
            div()
                .styles(layout.area("navigation"))
                .sticky()
                .insetBlockStart(Chrome.NAV)
                .blockSize(dvh(100).minus(Chrome.NAV))
                .overflowY(Overflow.AUTO)
                .borderInlineEnd(
                    Border.hairline(Tokens.BORDER_SUBTLE))
                .child(Sidebar.docsNav(page.path())),
            full ? new Guide(article) : article,
            toc);
  }

  /// Only the full guide contains Markdown, section headings and the livestream thumbnail.
  private record Guide(TagElement article) implements DocumentScope {
    @Override
    public TagElement expand(DocumentContext context) {
      return article;
    }

    @Override
    public void configureScope(ScopeStyle scope) {
      scope
        .select(":scope > p, :scope > ul, :scope > ol", s -> s.mb(rem(1.25)))
        .select(":scope > ul, :scope > ol", s -> s.ps(rem(2)))
        .select(":scope > ul > li + li", s -> s.mt(em(0.25)))
        .select(":scope h2", s -> s.typography(ReduxTheme.SECTION)
            .mt(rem(2.5)).mb(rem(1)))
        .select(":scope h3", s -> s.typography(ReduxTheme.SUBSECTION)
            .mt(rem(2)).mb(rem(1)))
        .select(":scope img", s -> s.maxInlineSize(pct(100)).blockSize(auto()))
        // The 480 × 360 thumbnail includes black bars around a 16:9 frame.
        .select(":scope img[src$='learn-modern-redux.jpg']",
            new ImageFocus(480, 360, 240, 180).crop(16, 9))
        .on(Chrome.WIDTHS.only(Chrome.Width.PHONE), q -> q
            .select(":scope > p, :scope > ul, :scope > ol", s -> s.mb(em(1.25)))
            .select(":scope h2", s -> s.fontSize(px(22.5))
                .mt(px(37.5)).mb(px(18.75)))
            .select(":scope h3", s -> s.fontSize(px(18.75))
                .mt(px(30)).mb(px(18.75))));
    }
  }

  private static Breadcrumbs breadcrumbs(Catalog.Page page) {
    var category = categoryLabel(page.path());
    return Breadcrumbs.of(
            new Link("/", "Home"),
            new Link(Catalog.href(categoryHref(page.path())), category),
            new Link(Catalog.href(page.path()), page.navLabel()))
        .label("Breadcrumbs")
        .scopeStyles(scope -> scope
            .part(Breadcrumbs.LIST, s -> s.fontSize(px(12)).gap(em(1))
                .minBlockSize(em(2.5)))
            .part(Breadcrumbs.SEPARATOR, s -> s.content(CssContent.decorative("›")).fontSize(em(1.25)))
            .part(Breadcrumbs.CURRENT, s -> s.bg(Tokens.SURFACE_SUBTLE)
                .textColor(Tokens.ACCENT_TEXT).fontWeight(400).rounded(Tokens.RADIUS_FULL)
                .px(em(0.75)).py(em(0.4))));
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
