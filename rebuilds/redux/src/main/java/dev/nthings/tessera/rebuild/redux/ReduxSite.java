package dev.nthings.tessera.rebuild.redux;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.core.Elements.p;

import dev.nthings.tessera.core.Elements;

import dev.nthings.tessera.compiler.Asset;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.compiler.PageDocument;
import dev.nthings.tessera.compiler.SiteDefinition;
import dev.nthings.tessera.compiler.SitePreviewServer;
import dev.nthings.tessera.compiler.SiteRoute;
import dev.nthings.tessera.compiler.SiteWriter;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.document.DocumentElement;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class ReduxSite {
  private ReduxSite() {}

  public static SiteDefinition createDefinition() {
    var routes = new ArrayList<SiteRoute>();
    for (var page : Catalog.PAGES) {
      routes.add(route(page));
    }
    routes.add(
        SiteRoute.notFound(
            PageDocument.of(
                    "Page Not Found | Redux",
                    new Chrome(
                        Catalog.BY_PATH.get(Catalog.HOME),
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

  private static SiteRoute route(Catalog.Page page) {
    DocumentContent body;
    String title;
    String description;
    if (page.path().equals(Catalog.HOME)) {
      body = HomePage.body();
      title = "Redux - A JS library for predictable and maintainable global state management | Redux";
      description = "A JS library for predictable and maintainable global state management";
    } else if (page.path().equals(Catalog.GETTING_STARTED)) {
      body = DocsPages.gettingStarted();
      title = "Getting Started with Redux | Redux";
      description = "Introduction > Getting Started: Resources to get started learning and using Redux";
    } else if (page.category().equals("Docs")) {
      body = DocsPages.stub(page);
      title = page.title() + " | Redux";
      description = page.heading();
    } else {
      body = DocsPages.library(page);
      title = page.title() + " | Redux";
      description = page.heading();
    }
    return SiteRoute.of(
            page.path(),
            PageDocument.of(title, new Chrome(page, body)).withDescription(description))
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
                        .root(s -> s.fontSize(CssLength.px(17)).scrollPaddingBlockStart(CssLength.rem(5)))
                        .select("body", s -> s.m(CssLength.zero()))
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
