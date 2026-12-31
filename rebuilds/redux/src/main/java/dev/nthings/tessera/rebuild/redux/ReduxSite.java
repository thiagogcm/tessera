package dev.nthings.tessera.rebuild.redux;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.core.Elements.p;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.asset.OutputMode;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.compiler.SiteProject;
import dev.nthings.tessera.site.SiteNavigation;
import dev.nthings.tessera.site.SiteRoute;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.ScrollbarGutter;
import dev.nthings.tessera.document.DocumentComponent;
import dev.nthings.tessera.document.DocumentElement;
import java.net.URI;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class ReduxSite implements SiteProject {
  static final Path RESOURCES = Path.of("src/main/resources");

  @Override
  public SiteDefinition definition() {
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
                        DocumentElement.of(Chrome.content(Elements.main()).p(CssLength.rem(2)))
                            .child(h1("Page Not Found"))
                            .child(p("We could not find what you were looking for."))
                            .child(p().child(a("/", "Go to homepage"))))))
                .withSearch(
                    dev.nthings.tessera.site.SearchMetadata.of("Page Not Found").withExcluded()));
    var site = SiteDefinition.of(routes)
        .withIcon(image("redux.svg"))
        .withAssets(image("netlify.svg"), image("learn-modern-redux.jpg"));
    var url = System.getenv("RECONSTRUCTION_URL");
    return url == null ? site : site.withBaseUrl(URI.create(url));
  }

  private static Asset image(String name) {
    return Asset.file("/img/" + name, RESOURCES.resolve("img").resolve(name));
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
            dev.nthings.tessera.site.NavigationMetadata.of(page.navLabel()).withGroup(page.category()))
        .withSearch(
            dev.nthings.tessera.site.SearchMetadata.of(page.title()).withCategory(page.category()));
  }

  @Override
  public Compiler compiler() {
    return Compiler.forSite()
        .withOutputMode(OutputMode.external("/assets", OutputMode.Stylesheets.ROUTE))
        .withTheme(ReduxTheme.theme())
        .withDocumentStyles(
            document ->
                document
                    .root(s -> s.scrollbarGutter(ScrollbarGutter.AUTO).fontSize(CssLength.px(17)).scrollPaddingBlockStart(CssLength.rem(5)))
                    .select("body", s -> s.m(CssLength.zero()))
                    .select("article a", s -> s.textDecorationNone())
                    .select("article a:hover, article a:focus-visible", s -> s.underline())
                    .select("article nav", s -> s.fontSize(CssLength.rem(0.8)))
                    .on(Chrome.WIDTHS.only(Chrome.Width.PHONE), q -> q
                        .select("article nav", s -> s.fontSize(CssLength.rem(0.7))))
                    .select(
                        "a",
                        s -> s.textColor(dev.nthings.tessera.css.Tokens.ACCENT_TEXT)));
  }
}
