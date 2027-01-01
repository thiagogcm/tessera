package dev.nthings.tessera.site;

import static dev.nthings.tessera.core.Elements.h2;
import static dev.nthings.tessera.core.Elements.main;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.tuple;
import static dev.nthings.tessera.support.SiteFixtures.documentationRoutes;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.components.Card;
import dev.nthings.tessera.components.ContentTabs;
import dev.nthings.tessera.components.Heading;
import dev.nthings.tessera.components.Section;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.MathTag;
import dev.nthings.tessera.document.components.Footnote;
import dev.nthings.tessera.document.components.Footnotes;
import dev.nthings.tessera.document.components.SocialMeta;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.page.SeoMetadata;
import dev.nthings.tessera.support.Json;
import dev.nthings.tessera.support.RenderedPage;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.jsoup.parser.Parser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Generated site artifacts")
class SiteArtifactsTest {

  private static SiteRoute page(String path) {
    return SiteRoute.of(path, PageDocument.of(path, main().text(path)));
  }

  @Test
  @DisplayName("the sitemap lists each page's published URL under the base URL, ASCII-encoded")
  void listsPublishedUrlsInTheSitemap() {
    var routes = List.of(page("/"), page("/guide"), page("/guides/café"), page("/notes.html"));
    var site =
        Compiler.forSite()
            .compile(SiteDefinition.of(routes).withBaseUrl(URI.create("https://tessera.dev/")));

    var sitemap = Jsoup.parse(site.sitemapXml(), Parser.xmlParser());
    assertThat(sitemap.select("urlset > url > loc"))
        .extracting(Element::text)
        .containsExactly(
            "https://tessera.dev/",
            "https://tessera.dev/guide/",
            "https://tessera.dev/guides/caf%C3%A9/",
            "https://tessera.dev/notes.html");
  }

  @Test
  @DisplayName("with a base URL each page links its published URL as canonical unless it sets one")
  void linksCanonicalUrlsUnderTheBaseUrl() {
    var own = URI.create("https://example.com/original/");
    var site =
        Compiler.forSite()
            .compile(
                SiteDefinition.of(
                        page("/"),
                        page("/guides/café"),
                        SiteRoute.of(
                            "/copy",
                            PageDocument.of("Copy", main().text("copy"))
                                .withSeo(SeoMetadata.defaults().withCanonicalUrl(own))))
                    .withBaseUrl(URI.create("https://tessera.dev/")));

    assertThat(canonicalHref(site, "/")).isEqualTo("https://tessera.dev/");
    assertThat(canonicalHref(site, "/guides/café"))
        .isEqualTo("https://tessera.dev/guides/caf%C3%A9/");
    assertThat(canonicalHref(site, "/copy")).isEqualTo(own.toString());
    assertThat(site.sitemapXml()).doesNotContain("/copy/", own.toString());
  }

  @Test
  void socialPreviewsUseCanonicalUrlAndPublishedImageOrigin() {
    var seo = SeoMetadata.defaults().withCanonicalUrl(URI.create("https://original.example/post/"));
    var body =
        Elements.fragment(SocialMeta.of("Post").withImage("/preview.png"), main().text("Copy"));
    var route =
        SiteRoute.of("/copy", PageDocument.of("Copy", body).withSeo(seo))
            .withSearch(SearchMetadata.of("Copy").withExcluded());
    var site =
        Compiler.forSite()
            .compile(SiteDefinition.of(route).withBaseUrl(URI.create("https://copy.example")));
    var html = RenderedPage.of(site, "/copy").dom();
    assertThat(html.select("meta[property=og:url]").attr("content"))
        .isEqualTo("https://original.example/post/");
    assertThat(html.select("meta[property=og:image]").attr("content"))
        .isEqualTo("https://copy.example/preview.png");
    assertThat(Json.parse(site.searchIndexJson()).list()).isEmpty();
  }

  @Test
  void separatesSearchFromPageAndCrawlerMetadata() {
    var hidden = SearchMetadata.of("Hidden").withExcluded();
    var doc =
        PageDocument.of(
                "Architecture",
                Elements.fragment(SocialMeta.of("Preview"), main().text("Components")))
            .withDescription("Page summary")
            .withSeo(SeoMetadata.defaults().withNoIndex().withNoFollow());
    var site =
        Compiler.forSite()
            .compile(
                SiteDefinition.of(
                        SiteRoute.of(
                                "/",
                                PageDocument.of("Start", main().text("Home"))
                                    .withSeo(
                                        SeoMetadata.defaults()
                                            .withLastModified(LocalDate.of(2026, 1, 5))))
                            .withSearch(hidden),
                        SiteRoute.of("/guide", doc)
                            .withNavigation(NavigationMetadata.of("Guide").withHidden())
                            .withSearch(
                                SearchMetadata.of("Architecture (Tessera)")
                                    .withDescription("Search summary")
                                    .withCategory("Docs")),
                        SiteRoute.of(
                                "/extra",
                                PageDocument.of("Extra", main())
                                    .withSeo(SeoMetadata.defaults().withoutSitemap()))
                            .withSearch(hidden))
                    .withBaseUrl(URI.create("https://example.org")));
    var entries = Json.parse(site.searchIndexJson()).list();
    assertThat(entries).hasSize(1);
    var entry = entries.getFirst();
    assertThat(entry.get("title").string()).isEqualTo("Architecture (Tessera)");
    assertThat(entry.get("category").string()).isEqualTo("Docs");
    assertThat(entry.get("description").string()).isEqualTo("Search summary");
    assertThat(entry.get("text").string()).contains("Components");
    var html = RenderedPage.of(site, "/guide").dom();
    assertThat(html.title()).isEqualTo("Architecture");
    assertThat(html.select("meta[name=description]").attr("content")).isEqualTo("Page summary");
    assertThat(html.select("meta[name=robots]").attr("content")).isEqualTo("noindex, nofollow");
    assertThat(html.select("meta[property=og:title]").attr("content")).isEqualTo("Preview");
    assertThat(site.sitemapXml())
        .contains("<lastmod>2026-01-05</lastmod>")
        .doesNotContain("/guide/", "/extra/");
  }

  @Test
  @DisplayName("without a base URL pages have no canonical link of their own")
  void omitsCanonicalUrlsWithoutBaseUrl() {
    var site = Compiler.forSite().compile(SiteDefinition.of(page("/"), page("/guide")));

    assertThat(RenderedPage.of(site, "/guide").elements("link[rel=canonical]")).isEmpty();
  }

  private static String canonicalHref(CompiledSite site, String route) {
    return RenderedPage.of(site, route).element("link[rel=canonical]").attr("href");
  }

  @Test
  @DisplayName("without a base URL no sitemap is published")
  void omitsTheSitemapWithoutBaseUrl() {
    var site = Compiler.forSite().compile(SiteDefinition.of(documentationRoutes()));

    assertThat(site.sitemapXml()).isNull();
    assertThat(site.assets()).doesNotContainKey("/sitemap.xml");
  }

  @Test
  @DisplayName("the search index lists each route's title, description and outlined sections")
  void indexesRoutesAndSections() {
    var site = SiteDefinition.of(documentationRoutes());
    var index = Json.parse(Compiler.forSite().compile(site).searchIndexJson()).list();

    assertThat(index)
        .extracting(
            entry -> site.route(entry.get("path").string()).orElseThrow().path(),
            entry -> entry.get("title").string(),
            entry -> entry.keys().contains("description"))
        .containsExactly(
            tuple("/", "Tessera Home", true),
            tuple("/guide/", "Getting Started", false),
            tuple("/faq/", "FAQ", false));
    assertThat(index.getFirst().get("description").string()).isEqualTo("Static HTML/CSS compiler");
    assertThat(index.get(1).get("headings").list())
        .extracting(
            heading -> heading.get("id").string(),
            heading -> heading.get("title").string(),
            heading -> heading.get("level").intValue())
        .containsExactly(
            tuple("quickstart", "Quick Start", 2), tuple("config", "Configuration", 3));
    assertThat(index.get(2).get("headings").list()).isEmpty();
  }

  @Test
  void partitionsProseAndExcludesPageChrome() {
    var body =
        main()
            .children(
                Elements.nav().text("Menu"),
                p("Intro"),
                p().attr("data-search-ignore", "").text("Ignored"),
                Elements.pre().text("Example"),
                Section.of("one", "One").child(p("First")),
                Section.of("two", "Two")
                    .child(
                        p("Energy is ")
                            .child(
                                Elements.el(MathTag.MATH)
                                    .child(
                                        Elements.el(MathTag.SEMANTICS)
                                            .children(
                                                Elements.el(MathTag.MI).text("E"),
                                                Elements.el(MathTag.ANNOTATION)
                                                    .text("\\mathrm{E}"))))));
    var route =
        SiteRoute.of("/café", PageDocument.of("Test", body))
            .withSearch(SearchMetadata.of("Example").withKeywords(List.of("a\"b", "tag")));
    var site = Compiler.forSite().compile(SiteDefinition.of(route));
    var entry = Json.parse(site.searchIndexJson()).list().getFirst();
    assertThat(entry.get("url").string()).isEqualTo("/caf%C3%A9/");
    assertThat(entry.get("keywords").list())
        .extracting(item -> item.string())
        .containsExactly("a\"b", "tag");
    assertThat(entry.get("text").string()).isEqualTo("Intro");
    assertThat(entry.get("headings").list())
        .extracting(item -> item.get("text").string())
        .containsExactly("First", "Energy is E");
  }

  @Test
  @DisplayName("the text of closed tabs is indexed, except in a tab the reader cannot open")
  void indexesClosedTabs() {
    var tabs =
        ContentTabs.of("Build tool")
            .tab("maven", "Maven", p("Run verify"))
            .tab("gradle", "Gradle", p("Run check"))
            .disabledTab("bazel", "Bazel", p("Not supported yet"));
    var page = PageDocument.of("Build", main(tabs));
    var site = Compiler.forSite().compile(SiteDefinition.of(SiteRoute.of("/", page)));
    var entry = Json.parse(site.searchIndexJson()).list().getFirst();

    assertThat(entry.get("text").string()).isEqualTo("Run verify Run check");
  }

  @Test
  @DisplayName("indexed text has single spaces, and its quotes and backslashes survive")
  void collapsesWhitespaceInIndexedText() {
    var body = main(p(" \t one\n\n two\u00a0three\f\"four\" \\five "));
    var site =
        Compiler.forSite()
            .compile(SiteDefinition.of(SiteRoute.of("/", PageDocument.of("Test", body))));
    var entry = Json.parse(site.searchIndexJson()).list().getFirst();

    assertThat(entry.get("text").string()).isEqualTo("one two\u00a0three \"four\" \\five");
  }

  @Test
  @DisplayName("indexed sections point at anchors on the page and skip interface headings")
  void indexesOnlyOutlinedHeadings() {
    var target = ElementRef.scoped("custom");
    var body =
        main()
            .children(
                Heading.of(
                        2, "Custom section", Elements.code().text("mvn"), Elements.text(" install"))
                    .id(target)
                    .outline(target),
                h2().text("Toolbar"),
                Card.of("Widget").headingLevel(2))
            .children(
                Footnotes.of().title("Notes"), p().child(Footnote.of("A detail.").reference()));
    var site =
        Compiler.forSite()
            .compile(SiteDefinition.of(SiteRoute.of("/", PageDocument.of("Custom", body))));

    var headings = Json.parse(site.searchIndexJson()).list().getFirst().get("headings").list();
    assertThat(headings)
        .extracting(heading -> heading.get("title").string())
        .containsExactly("Custom section");
    var anchor = RenderedPage.of(site, "/").elementById(headings.getFirst().get("id").string());
    assertThat(anchor.text()).isEqualTo("mvn install");
  }

  @Test
  @DisplayName(
      "titles and descriptions with quotes, backslashes and control characters stay valid JSON")
  void escapesSearchIndexStrings() {
    var title = "Say \"hi\" \\ café";
    var description = "Col1\tCol2\nRow\u0001\u001f end";
    var site =
        Compiler.forSite()
            .compile(
                SiteDefinition.of(
                    SiteRoute.of(
                            "/",
                            PageDocument.of("Home", main().text("x")).withDescription(description))
                        .withSearch(SearchMetadata.of(title))));

    var entry = Json.parse(site.searchIndexJson()).list().getFirst();
    assertThat(entry.get("title").string()).isEqualTo(title);
    assertThat(entry.get("description").string()).isEqualTo(description);
  }
}
