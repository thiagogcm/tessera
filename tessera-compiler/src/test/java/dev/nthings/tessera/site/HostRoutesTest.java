package dev.nthings.tessera.site;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.main;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.asset.OutputMode;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.support.Diagnostics;
import java.net.URI;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Host routes and redirects")
class HostRoutesTest {
  /// A home page and a guide, with `link` on the home page.
  private static SiteDefinition site(Content link) {
    return SiteDefinition.of(
            SiteRoute.of("/", PageDocument.of("Home", main().child(link))),
            SiteRoute.of("/guide", PageDocument.of("Guide", main().text("Guide"))))
        .withBaseUrl(URI.create("https://example.com"));
  }

  @Test
  @DisplayName("a host path under the assets directory is not cached as immutable")
  void hostPathsStayOutOfImmutableCacheRules() {
    var site =
        SiteDefinition.of(SiteRoute.of("/", PageDocument.of("Home", main().text("Home"))))
            .withDynamicRoutes("/assets/activity")
            .withRedirect("/assets/old", "/");
    var result = Compiler.forSite().compile(site);
    assertThat(result.headersFile()).doesNotContain("/assets/*").contains("/assets/styles/*");
  }

  @Test
  @DisplayName("the stylesheets of all routes share one cache rule beside the site's own assets")
  void routeStylesheetsShareOneRule() {
    var routes =
        IntStream.range(0, 5)
            .mapToObj(n ->
                SiteRoute.of(
                    "/page-" + n, "Page " + n, main(p("Text").fontSize(CssLength.px(20 + n)))))
            .toList();
    var result =
        Compiler.forSite()
            .withOutputMode(OutputMode.external("/assets", OutputMode.Stylesheets.ROUTE))
            .compile(
                SiteDefinition.of(routes)
                    .withAssets(List.of(Asset.text("/assets/robots-note.txt", "Hello"))));

    assertThat(result.page("/page-4").stylesheets())
        .isNotEqualTo(result.page("/page-1").stylesheets());
    assertThat(result.headersFile().lines().filter(line -> line.startsWith("/assets/styles")))
        .containsExactly("/assets/styles/*");
  }

  @Test
  @DisplayName("a dynamic route is linked by its exact path and publishes no file")
  void dynamicRoutesAreExactAndNeverPublished() {
    var definition =
        site(a("/api/export?format=json").text("export"))
            .withDynamicRoutes("/api/export")
            .withRedirect("/download", "/api/export")
            .withLinkSpeculation(LinkSpeculation.PRERENDER);
    var compiled = Compiler.forSite().compile(definition);
    assertThat(compiled.pages()).doesNotContainKey("/api/export");
    assertThat(compiled.assets()).doesNotContainKey("/api/export");
    assertThat(compiled.sitemapXml()).doesNotContain("/api/export");
    var withoutEndpoint = definition.withDynamicRoutes("/api");
    assertThat(Diagnostics.rules(() -> Compiler.forSite().compile(withoutEndpoint)))
        .containsExactly("invalid-redirect");
    assertThat(
            Diagnostics.rules(() ->
                Compiler.forSite()
                    .compile(site(a("/api/export").text("export")).withDynamicRoutes("/api"))))
        .contains("missing-route-or-asset");
  }

  @Test
  @DisplayName("a dynamic route cannot take the path of a page or a generated file")
  void rejectsAmbiguousHostRoutes() {
    var definition = site(a("/guide").text("guide"));
    for (var path : List.of("/guide/", "/guide/index.html", "/_headers", "/search-index.json")) {
      assertThat(
              Diagnostics.rules(
                  () -> Compiler.forSite().compile(definition.withDynamicRoutes(path))))
          .contains("host-route-conflict");
    }
  }

  @Test
  @DisplayName("an endpoint can share its path with a directory of files")
  void endpointsShareDirectoriesWithFiles() {
    var site =
        site(a("/api/schema.json").text("schema"))
            .withDynamicRoutes("/api")
            .withAssets(List.of(Asset.text("/api/schema.json", "{}")));
    assertThat(Compiler.forSite().compile(site).assets()).containsKey("/api/schema.json");
  }

  @Test
  @DisplayName("redirect chains, loops and redirected endpoints are rejected when defined")
  void rejectsRedirectChainsAndRedirectedEndpointsWhenDefined() {
    var definition = site(a("/guide").text("guide"));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> definition.withRedirect("/a", "/b").withRedirect("/b", "/a"));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> definition.withRedirect("/a", "/guide").withRedirect("/b", "/a"));
    assertThatIllegalArgumentException().isThrownBy(() -> definition.withRedirect("/a", "/a"));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> definition.withRedirect("/api", "/guide").withDynamicRoutes("/api"));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> definition.withRedirect("/a b", "/guide"));
  }
}
