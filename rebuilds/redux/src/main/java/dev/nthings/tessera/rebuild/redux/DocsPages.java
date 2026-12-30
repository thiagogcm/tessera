package dev.nthings.tessera.rebuild.redux;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.article;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.core.Elements.p;

import dev.nthings.tessera.components.Breadcrumbs;
import dev.nthings.tessera.components.CodeBlock;
import dev.nthings.tessera.components.Link;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.css.Animatable;
import dev.nthings.tessera.css.Animation;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssContent;
import dev.nthings.tessera.css.CssDuration;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Easing;
import dev.nthings.tessera.css.GridTemplate;
import dev.nthings.tessera.css.GridTrack;
import dev.nthings.tessera.css.ImageFocus;
import dev.nthings.tessera.css.Keyframes;
import dev.nthings.tessera.css.Overflow;
import dev.nthings.tessera.css.ResponsiveGrid;
import dev.nthings.tessera.css.ScopeStyle;
import dev.nthings.tessera.css.Shadow;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.TimelineAxis;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.Transform;
import dev.nthings.tessera.css.Transition;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.DocumentScope;
import dev.nthings.tessera.document.components.CodeControls;
import dev.nthings.tessera.document.components.TableOfContents;
import dev.nthings.tessera.diagnostic.ContentOrigin;
import dev.nthings.tessera.markdown.Markdown;
import java.io.IOException;
import java.io.UncheckedIOException;

final class DocsPages {
  private DocsPages() {}

  // A long example keeps a hint on the side with more code, even with overlay scrollbars.
  private static final Animation CODE_EDGES = codeEdges();

  private static Animation codeEdges() {
    var edge = Shadow.inset(CssLength.zero(), CssLength.px(10), CssLength.px(-8), Tokens.TEXT_MUTED);
    var left = edge.offsetX(CssLength.px(10));
    var right = edge.offsetX(CssLength.px(-10));
    var hints = Keyframes.named("code-edges")
        .start(s -> s.shadow(right))
        .at(8, s -> s.shadow(right, left))
        .at(92, s -> s.shadow(right, left))
        .end(s -> s.shadow(edge, left));
    return Animation.ownScroll(hints).along(TimelineAxis.INLINE);
  }

  static DocumentContent gettingStarted(DocumentContent pager) {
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
                  .root(s -> s.my(CssLength.em(1.25))
                      .on(Chrome.WIDTHS.only(Chrome.Width.PHONE), phone -> phone.my(CssLength.em(1))))
                  .part(CodeBlock.HEADER, s -> s.hidden())
                  .part(CodeBlock.PRE, s -> s.animation(CODE_EDGES).fontSize(CssLength.em(0.875))
                      .py(CssLength.em(1.125)).lineHeight(1.58)));
              return CodeControls.of(block).separateToolbar().wrapButton().copyButton();
            })
            .withUrlResolver(MarkdownLinks::resolve);
    try {
      var page = markdown.parse(ReduxSite.RESOURCES.resolve("content/getting-started.md"));
      return layout(Catalog.BY_PATH.get(Catalog.GETTING_STARTED), page.body(), true, pager);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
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
            Chrome.content(Elements.main())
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
    var desktop = Chrome.WIDTHS.atLeast(Chrome.Width.DESKTOP);
    var layout = ResponsiveGrid.of(Chrome.WIDTHS, width -> switch (width) {
      case PHONE -> GridTemplate.of("article").omit("navigation", "outline");
      case DESKTOP, FULL_NAV -> GridTemplate.of("navigation article outline")
          .columns(CssLength.px(300), GridTrack.flexible(), CssLength.pct(19.8));
    });
    var crumbs = breadcrumbs(page);
    var article =
        DocumentElement.of(
                Chrome.content(article())
                    .styles(layout.area("article"))
                    .minInlineSize(CssLength.zero())
                    .px(CssLength.rem(1))
                    .py(CssLength.rem(1))
                    .on(Chrome.WIDTHS.only(Chrome.Width.PHONE), s -> s.fontSize(CssLength.px(15)).p(CssLength.px(15))))
            .child(crumbs);
    if (full) {
      article.child(DocumentElement.of(div()
              .on(desktop, s -> s.hidden())
              .bg(Tokens.SURFACE_SUBTLE).rounded(CssLength.px(6))
              .my(CssLength.px(15)).px(CssLength.px(12)))
          .child(TableOfContents.of("On this page").levels(2, 4).scopeId("mobile-toc")
              .initiallyCollapsed()
              .scopeStyles(scope -> scope
                  .part(TableOfContents.DISCLOSURE, s -> s.border(Border.none()).ps(CssLength.zero()))
                  .part(TableOfContents.SUMMARY, s -> s.fontSize(CssLength.px(15)).fontWeight(400)
                      .textColor(Tokens.TEXT_PRIMARY).px(CssLength.zero()).py(CssLength.px(4))
                      .minBlockSize(CssLength.px(32)).transition(Transition.controlFeedback())
                      .on(State.anyOf(State.HOVER, State.FOCUS_VISIBLE), h -> h.textColor(Tokens.ACCENT_TEXT))
                      .on(State.FOCUS_VISIBLE, focus -> focus.focusRing(Tokens.ACCENT_PRIMARY)))
                  .part(TableOfContents.CHEVRON, s -> s.transform(Transform.rotate(90))
                      .transition(Transition.of(CssDuration.ms(180), Easing.easeOut(),
                          Animatable.TRANSFORM).whenMotionSafe())
                      .inlineSize(CssLength.px(20)).blockSize(CssLength.px(20)))
                  .part(TableOfContents.OPEN_CHEVRON, s -> s.transform(Transform.rotate(270))))));
    }
    article
            .child(h1(page.heading()).typography(ReduxTheme.TITLE)
                .mt(CssLength.rem(1)).mb(CssLength.rem(1.5))
                .on(Chrome.WIDTHS.only(Chrome.Width.PHONE), s -> s.fontSize(CssLength.px(30))
                    .mt(CssLength.px(12)).mb(CssLength.px(22.5))))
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
                      div("Last updated on Sep 23, 2026")));
    }
    article.child(pager);

    var toc =
        DocumentElement.of(
                div().sticky().insetBlockStart(Chrome.NAV).p(CssLength.rem(1))
                    .styles(layout.area("outline")))
            .child(full ? TableOfContents.of("Page outline").levels(2, 4).scopeId("docs-toc") : div());

    return DocumentElement.of(
            Elements.main().styles(layout).itemsStart())
        .child(
            div()
                .styles(layout.area("navigation"))
                .sticky()
                .insetBlockStart(Chrome.NAV)
                .blockSize(CssLength.dvh(100).minus(Chrome.NAV))
                .overflowY(Overflow.AUTO)
                .borderInlineEnd(
                    Border.hairline(Tokens.BORDER_SUBTLE))
                .child(Sidebar.docsNav(page.path())))
        .child(full ? new Guide(article) : article)
        .child(toc);
  }

  /// Only the full guide contains Markdown, section headings and the livestream thumbnail.
  private record Guide(DocumentElement article) implements DocumentScope {
    @Override
    public DocumentElement expand(DocumentContext context) {
      return article;
    }

    @Override
    public void configureScope(ScopeStyle scope) {
      scope
        .select(":scope > p, :scope > ul, :scope > ol", s -> s.mb(CssLength.rem(1.25)))
        .select(":scope > ul, :scope > ol", s -> s.ps(CssLength.rem(2)))
        .select(":scope > ul > li + li", s -> s.mt(CssLength.em(0.25)))
        .select(":scope h2", s -> s.typography(ReduxTheme.SECTION)
            .mt(CssLength.rem(2.5)).mb(CssLength.rem(1)))
        .select(":scope h3", s -> s.typography(ReduxTheme.SUBSECTION)
            .mt(CssLength.rem(2)).mb(CssLength.rem(1)))
        .select(":scope img", s -> s.maxInlineSize(CssLength.pct(100)).blockSize(CssLength.auto()))
        // The 480 × 360 thumbnail includes black bars around a 16:9 frame.
        .select(":scope img[src$='learn-modern-redux.jpg']",
            new ImageFocus(480, 360, 240, 180).crop(16, 9))
        .on(Chrome.WIDTHS.only(Chrome.Width.PHONE), q -> q
            .select(":scope > p, :scope > ul, :scope > ol", s -> s.mb(CssLength.em(1.25)))
            .select(":scope h2", s -> s.fontSize(CssLength.px(22.5))
                .mt(CssLength.px(37.5)).mb(CssLength.px(18.75)))
            .select(":scope h3", s -> s.fontSize(CssLength.px(18.75))
                .mt(CssLength.px(30)).mb(CssLength.px(18.75))));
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
            .part(Breadcrumbs.LIST, s -> s.fontSize(CssLength.px(12)).gap(CssLength.em(1))
                .minBlockSize(CssLength.em(2.5)))
            .part(Breadcrumbs.SEPARATOR, s -> s.content(CssContent.decorative("›")).fontSize(CssLength.em(1.25)))
            .part(Breadcrumbs.CURRENT, s -> s.bg(Tokens.SURFACE_SUBTLE)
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
