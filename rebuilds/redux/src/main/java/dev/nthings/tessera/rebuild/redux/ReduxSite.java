package dev.nthings.tessera.rebuild.redux;

import module java.base;
import module dev.nthings.tessera.compiler;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

public final class ReduxSite implements SiteProject {
  static final Path RESOURCES = Path.of("src/main/resources");

  @Override
  public SiteDefinition definition() {
    var pages = Stream.concat(Catalog.PAGES.stream().map(ReduxSite::page), Stream.of(notFound()));
    var site = SiteDefinition.of(pages.toList())
        .withLayout(Chrome::wrap)
        .withTitleSuffix(" | Redux")
        .withIcon(image("redux.svg"))
        .withAssets(image("netlify.svg"), image("learn-modern-redux.jpg"));
    var url = System.getenv("RECONSTRUCTION_URL");
    return url == null ? site : site.withBaseUrl(URI.create(url));
  }

  private static Asset image(String name) {
    return Asset.file("/img/" + name, RESOURCES.resolve("img").resolve(name));
  }

  private static SiteRoute page(Catalog.Page page) {
    var route = SiteRoute.of(page.path(), page.title(), body(page))
        .withDescription(page.heading())
        .withLabel(page.navLabel())
        .withGroup(page.category());
    return switch (page.path()) {
      case Catalog.HOME -> route
          .withDocumentTitle("Redux - A JS library for predictable and maintainable global state management | Redux")
          .withDescription("A JS library for predictable and maintainable global state management");
      case Catalog.GETTING_STARTED -> route
          .withDocumentTitle("Getting Started with Redux | Redux")
          .withDescription("Introduction > Getting Started: Resources to get started learning and using Redux");
      default -> route;
    };
  }

  private static Content body(Catalog.Page page) {
    return switch (page.path()) {
      case Catalog.HOME -> HomePage.body();
      case Catalog.GETTING_STARTED -> DocsPages.gettingStarted();
      default -> page.category().equals("Docs") ? DocsPages.stub(page) : DocsPages.library(page);
    };
  }

  private static SiteRoute notFound() {
    return SiteRoute.notFound(
        "Page Not Found",
        Chrome.content(main()).p(rem(2)).children(
            h1("Page Not Found"),
            p("We could not find what you were looking for."),
            p(a("/", "Go to homepage"))));
  }

  @Override
  public Compiler compiler() {
    return Compiler.forSite()
        .withOutputMode(OutputMode.external("/assets", OutputMode.Stylesheets.ROUTE))
        .withTheme(ReduxTheme.theme())
        .withDocumentStyles(
            document ->
                document
                    .root(s -> s.scrollbarGutter(ScrollbarGutter.AUTO).fontSize(px(17)).scrollPaddingBlockStart(rem(5)))
                    .select("body", s -> s.m(zero()))
                    .select("article a", s -> s.textDecorationNone())
                    .select("article a:hover, article a:focus-visible", s -> s.underline())
                    .select("article nav", s -> s.fontSize(rem(0.8)))
                    .on(Chrome.WIDTHS.only(Chrome.Width.PHONE), q -> q
                        .select("article nav", s -> s.fontSize(rem(0.7))))
                    .select(
                        "a",
                        s -> s.textColor(Tokens.ACCENT_TEXT)));
  }
}
