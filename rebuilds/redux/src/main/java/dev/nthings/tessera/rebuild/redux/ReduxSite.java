package dev.nthings.tessera.rebuild.redux;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.core.Elements.p;

import dev.nthings.tessera.compiler.Asset;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.compiler.PageDocument;
import dev.nthings.tessera.compiler.SiteDefinition;
import dev.nthings.tessera.compiler.SiteNavigation;
import dev.nthings.tessera.compiler.SitePreviewServer;
import dev.nthings.tessera.compiler.SiteRoute;
import dev.nthings.tessera.compiler.SiteWriter;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.ImageFocus;
import dev.nthings.tessera.document.DocumentComponent;
import dev.nthings.tessera.document.DocumentElement;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class ReduxSite {
  private ReduxSite() {}

  public static SiteDefinition createDefinition() {
    var routes = new ArrayList<SiteRoute>();
    var navigation = Collections.unmodifiableList(routes);
    // Pager order follows the sidebar, including nested categories.
    var docs = new ArrayList<SiteRoute>();
    DocumentComponent pager = context ->
        SiteNavigation.docPager(docs, context.address().orElseThrow());
    for (var page : Catalog.PAGES) {
      routes.add(route(page, navigation, pager));
    }
    var byPath = routes.stream().collect(java.util.stream.Collectors.toMap(
        route -> route.path().value(), route -> route));
    for (var page : Catalog.DOC_ORDER) {
      docs.add(java.util.Objects.requireNonNull(byPath.get(page.path())));
    }
    routes.add(
        SiteRoute.notFound(
            PageDocument.of(
                    "Page Not Found | Redux",
                    new Chrome(
                        navigation,
                        DocumentElement.of(Elements.main().p(CssLength.rem(2)))
                            .child(h1("Page Not Found"))
                            .child(p("We could not find what you were looking for."))
                            .child(p().child(a("/", "Go to homepage"))))))
                .withSearch(
                    dev.nthings.tessera.compiler.SearchMetadata.of("Page Not Found").excluded()));
    return SiteDefinition.of(routes)
        .withIcon(Asset.of("/img/redux.svg", Resources.bytes("/img/redux.svg")))
        .withAssets(
            List.of(
                Asset.of("/img/favicon.ico", Resources.bytes("/img/favicon.ico")),
                Asset.of("/img/netlify.svg", Resources.bytes("/img/netlify.svg")),
                Asset.of(
                    "/img/learn-modern-redux.jpg", Resources.bytes("/img/learn-modern-redux.jpg"))));
  }

  private static SiteRoute route(Catalog.Page page, List<SiteRoute> navigation, DocumentComponent pager) {
    DocumentContent body;
    String title;
    String description;
    if (page.path().equals(Catalog.HOME)) {
      body = HomePage.body();
      title = "Redux - A JS library for predictable and maintainable global state management | Redux";
      description = "A JS library for predictable and maintainable global state management";
    } else if (page.path().equals(Catalog.GETTING_STARTED)) {
      body = DocsPages.gettingStarted(pager);
      title = "Getting Started with Redux | Redux";
      description = "Introduction > Getting Started: Resources to get started learning and using Redux";
    } else if (page.category().equals("Docs")) {
      body = DocsPages.stub(page, pager);
      title = page.title() + " | Redux";
      description = page.heading();
    } else {
      body = DocsPages.library(page);
      title = page.title() + " | Redux";
      description = page.heading();
    }
    return SiteRoute.of(
            page.path(),
            PageDocument.of(title, new Chrome(navigation, body)).withDescription(description))
        .withNavigation(
            dev.nthings.tessera.compiler.NavigationMetadata.of(page.navLabel()).group(page.category()))
        .withSearch(
            dev.nthings.tessera.compiler.SearchMetadata.of(page.title()).category(page.category()));
  }

  public static void main(String[] args) throws InterruptedException {
    var output = Path.of("target/site");
    var serve = false;
    var port = 8088;
    for (var i = 0; i < args.length; i++) {
      switch (args[i]) {
        case "--serve" -> serve = true;
        case "--port" -> port = Integer.parseInt(args[++i]);
        default -> output = Path.of(args[i]);
      }
    }
    var compiled =
        Compiler.forSite()
            .withTheme(ReduxTheme.theme())
            .withDocumentStyles(
                document ->
                    document
                        .root(s -> s.css("scrollbar-gutter", "auto").fontSize(CssLength.px(17)).scrollPaddingBlockStart(CssLength.rem(5)))
                        .select("body", s -> s.m(CssLength.zero()))
                        .select("article > p, article > ul, article > ol", s -> s.mb(CssLength.rem(1.25)))
                        .select("article > ul, article > ol", s -> s.ps(CssLength.rem(2)))
                        .select("article > ul > li + li", s -> s.mt(CssLength.em(0.25)))
                        .select("article h2", s -> s.typography(ReduxTheme.SECTION)
                            .mt(CssLength.rem(2.5)).mb(CssLength.rem(1)))
                        .select("article h3", s -> s.typography(ReduxTheme.SUBSECTION)
                            .mt(CssLength.rem(2)).mb(CssLength.rem(1)))
                        .select("article img", s -> s.maxInlineSize(CssLength.pct(100)).blockSize(CssLength.auto()))
                        // The 480 × 360 thumbnail includes black bars around a 16:9 frame.
                        .select("article img[src$='learn-modern-redux.jpg']",
                            new ImageFocus(480, 360, 240, 180).crop(16, 9))
                        .select("article a", s -> s.textDecorationNone())
                        .select("article a:hover, article a:focus-visible", s -> s.underline())
                        .select("article nav", s -> s.fontSize(CssLength.rem(0.8)))
                        .on(Chrome.WIDTHS.only(Chrome.Width.PHONE), q -> q
                            .select("article nav", s -> s.fontSize(CssLength.rem(0.7)))
                            .select("article > p, article > ul, article > ol", s -> s.mb(CssLength.em(1.25)))
                            .select("article h2", s -> s.fontSize(CssLength.px(22.5))
                                .mt(CssLength.px(37.5)).mb(CssLength.px(18.75)))
                            .select("article h3", s -> s.fontSize(CssLength.px(18.75))
                                .mt(CssLength.px(30)).mb(CssLength.px(18.75))))
                        .select(
                            "a",
                            s -> s.textColor(dev.nthings.tessera.css.Tokens.ACCENT_TEXT)))
            .compile(createDefinition());
    SiteWriter.writeToDirectory(compiled, output);
    System.out.println("Wrote Redux rebuild to " + output.toAbsolutePath());
    if (serve) {
      try (var server = SitePreviewServer.start(compiled, port)) {
        System.out.println("Serving " + server.baseUrl());
        Thread.currentThread().join();
      }
    }
  }
}
