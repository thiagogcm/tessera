package dev.nthings.tessera.document;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.main;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.core.AriaCurrent;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import dev.nthings.tessera.support.RenderedPage;
import java.net.URI;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("Page address")
class PageAddressTest {

  private static final URI BASE = URI.create("https://tessera.dev/");

  @ParameterizedTest
  @CsvSource({
    "'/', /, /, https://tessera.dev/",
    "'guide/', /guide, /guide/, https://tessera.dev/guide/",
    "' /guides/café ', /guides/café, /guides/caf%C3%A9/, https://tessera.dev/guides/caf%C3%A9/",
    "'/about.html', /about.html, /about.html, https://tessera.dev/about.html"
  })
  @DisplayName("routes normalize to a document URI and an absolute URL under the base URL")
  void derivesUrlsFromTheRoutePath(
      String raw, String routePath, String documentUri, String absoluteUrl) {
    var address = PageAddress.of(raw).withBaseUrl(BASE);

    assertThat(address.routePath()).isEqualTo(routePath);
    assertThat(address.documentUri().toASCIIString()).isEqualTo(documentUri);
    assertThat(address.absoluteUrl()).hasValue(URI.create(absoluteUrl));
    assertThat(PageAddress.of(raw).absoluteUrl()).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "/",
        "example.com",
        "ftp://tessera.dev",
        "https://u:p@tessera.dev",
        "https://tessera.dev/?q",
        "https://tessera.dev/docs#start",
        "https://tessera.dev//docs",
        "https://tessera.dev/docs/../guides",
        "https://tessera.dev/caf%C3%A9"
      })
  @DisplayName("a base URL is an absolute http(s) URL whose path has plain segments")
  void rejectsInvalidBaseUrls(String baseUrl) {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> PageAddress.of("/guide").withBaseUrl(URI.create(baseUrl)));
  }

  @ParameterizedTest
  @ValueSource(strings = {"https://tessera.dev/docs", "https://tessera.dev/docs/"})
  @DisplayName("a page is published under the path of its base URL, and links keep the site root")
  void publishesUnderABasePath(String baseUrl) {
    var address = PageAddress.of("/guide").withBaseUrl(URI.create(baseUrl));

    assertThat(address.documentUri()).hasToString("/guide/");
    assertThat(address.absoluteUrl()).hasValue(URI.create("https://tessera.dev/docs/guide/"));
    assertThat(PageAddress.of("/").withBaseUrl(URI.create(baseUrl)).absoluteUrl())
        .hasValue(URI.create("https://tessera.dev/docs/"));
  }

  @ParameterizedTest
  @CsvSource({
    "/og.png, https://tessera.dev/docs/og.png",
    "og.png, https://tessera.dev/docs/guide/og.png",
    "?tab=2, https://tessera.dev/docs/guide/?tab=2",
    "https://example.com/og.png, https://example.com/og.png",
    "//example.com/og.png, https://example.com/og.png"
  })
  @DisplayName("a reference resolves to the absolute URL it leads to from the page")
  void resolvesAbsoluteUrls(String reference, String absolute) {
    var address = PageAddress.of("/guide").withBaseUrl(URI.create("https://tessera.dev/docs"));

    assertThat(address.absoluteUrl(URI.create(reference))).hasValue(URI.create(absolute));
  }

  @Test
  @DisplayName("without a base URL only an absolute reference has an absolute URL")
  void relativeReferencesNeedABaseUrl() {
    var address = PageAddress.of("/guide");

    assertThat(address.absoluteUrl(URI.create("/og.png"))).isEmpty();
    assertThat(address.absoluteUrl(URI.create("https://example.com/"))).isPresent();
  }

  @ParameterizedTest
  @CsvSource({
    "/guide/, true",
    "./, true",
    "https://tessera.dev/docs/guide/, true",
    "/docs/guide/, false",
    "../../docs/guide/, true",
    "../../guide/, false",
    "https://tessera.dev/guide/, false",
    "https://tessera.dev/docsguide/, false"
  })
  @DisplayName("isCurrent takes links from the site root and full URLs under the base path")
  void resolvesCurrentLinksUnderABasePath(String href, boolean current) {
    var address = PageAddress.of("/guide").withBaseUrl(URI.create("https://tessera.dev/docs"));

    assertThat(address.isCurrent(href)).as(href).isEqualTo(current);
  }

  @ParameterizedTest
  @CsvSource({
    "/guide/, true",
    "/guide, true",
    "/guide/index.html, true",
    "./, true",
    "../guide/?tab=2#install, true",
    "../../../guide/, true",
    "install/.., true",
    "install/%2E%2e/, true",
    "/guide//, false",
    "//tessera.dev//guide/, false",
    "#install, true",
    "?tab=2, true",
    "/, false",
    "/guide/install/, false",
    "/guides/, false",
    "https://tessera.dev/guide/, true",
    "//tessera.dev/guide, true",
    "https://TESSERA.dev:443/guide/, true",
    "http://tessera.dev/guide/, false",
    "https://example.com/guide/, false",
    "'http://[bad', false"
  })
  @DisplayName("isCurrent resolves links against the page URL")
  void resolvesCurrentLinks(String href, boolean current) {
    var address = PageAddress.of("/guide").withBaseUrl(BASE);

    assertThat(address.isCurrent(href)).as(href).isEqualTo(current);
  }

  @ParameterizedTest
  @ValueSource(strings = {"#step", "", "/tour/index.html", "index.html", "/tour/", "/tour", "./"})
  @DisplayName("a route that names its index file is current at each URL that serves it")
  void resolvesCurrentLinksOfAnIndexRoute(String href) {
    assertThat(PageAddress.of("/tour/index.html").isCurrent(href)).as(href).isTrue();
    assertThat(PageAddress.of("/tour/index.html").isCurrent("/")).isFalse();
  }

  @Test
  @DisplayName("without a base URL absolute links are never current")
  void absoluteLinksNeedABaseUrl() {
    assertThat(PageAddress.of("/guide").isCurrent("https://tessera.dev/guide/")).isFalse();
    assertThat(PageAddress.of("/guide").isCurrent("/guide/")).isTrue();
  }

  @Test
  @DisplayName("every site route sees its own address, absolute under the base URL")
  void siteRoutesSeeTheirAddress() {
    DocumentComponent layout =
        context -> {
          var address = context.address().orElseThrow();
          var nav =
              List.of("/", "/guide/").stream()
                  .map(href -> {
                    var link = a(href, href);
                    return address.isCurrent(href) ? link.ariaCurrent(AriaCurrent.PAGE) : link;
                  })
                  .toList();
          return main()
              .children(nav)
              .child(p(address.absoluteUrl().orElseThrow().toString()).id(ElementRef.page("url")));
        };
    var site =
        Compiler.forSite()
            .compile(
                SiteDefinition.of(
                        SiteRoute.of("/", PageDocument.of("Home", layout)),
                        SiteRoute.of("/guide", PageDocument.of("Guide", layout)))
                    .withBaseUrl(BASE));

    var guide = RenderedPage.of(site, "/guide");
    assertThat(guide.element("#url").text()).isEqualTo("https://tessera.dev/guide/");
    assertThat(guide.element("a[aria-current=page]")).hasAttribute("href", "/guide/");
    assertThat(RenderedPage.of(site, "/").element("a[aria-current=page]"))
        .hasAttribute("href", "/");
  }

  @Test
  @DisplayName("a page compiled on its own has no address")
  void standalonePagesHaveNoAddress() {
    DocumentComponent probe =
        context -> main(p(context.address().isPresent() ? "routed" : "standalone"));

    var page = RenderedPage.of(PageDocument.of("Alone", probe));

    assertThat(page.element("main > p").text()).isEqualTo("standalone");
  }
}
