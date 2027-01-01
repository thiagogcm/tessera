package dev.nthings.tessera.site;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.fragment;
import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.core.Elements.main;
import static dev.nthings.tessera.core.Elements.nav;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;
import static dev.nthings.tessera.support.HtmlAssertions.tuple;
import static dev.nthings.tessera.support.SiteFixtures.documentationRoutes;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.core.AriaCurrent;
import dev.nthings.tessera.core.Content;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("SiteDefinition")
class SiteDefinitionTest {

  @Test
  void literalAndCollectedSettingsReplaceAndSnapshotTheirInputs() {
    var logo = Asset.text("/logo.svg", "<svg/>");
    var icon = Asset.text("/icon.svg", "<svg/>");
    var files = new Asset[] {logo, icon};
    var face = FontFace.of("Inter", Asset.of("/inter.woff2", new byte[] {1}));
    var paths = new ArrayList<>(List.of("/health", "/api", "/health"));
    var site =
        SiteDefinition.of(documentationRoutes())
            .withAssets(files)
            .withFonts(face)
            .withDynamicRoutes(paths);
    files[0] = icon;
    paths.clear();
    assertThat(site.assets()).containsExactly(logo, icon);
    assertThat(site.fonts()).containsExactly(face);
    assertThat(site.dynamicRoutes()).containsExactly("/health", "/api");
    assertThat(site.withAssets(icon).assets()).containsExactly(icon);
    assertThat(site.withFonts().fonts()).isEmpty();
    assertThat(site.withAssets().assets()).isEmpty();
    var search = SearchMetadata.of("Guide").withKeywords("manual", "setup");
    assertThat(search.keywords()).containsExactly("manual", "setup");
    assertThat(search.withKeywords().keywords()).isEmpty();
  }

  @Test
  @DisplayName("finds a route by its normalized path, and nothing at an unregistered one")
  void findsRouteByNormalizedPath() {
    var site = SiteDefinition.of(documentationRoutes());

    assertThat(site.route("guide/"))
        .map(route -> route.navigation().label())
        .hasValue("Getting Started");
    assertThat(site.route("/missing")).isEmpty();
  }

  @Test
  @DisplayName("every page gets the layout and the title suffix, and keeps its own labels")
  void sharesTheLayoutAndTheTitleSuffix() {
    var site =
        SiteDefinition.of(
                SiteRoute.of("/", "Home", main(h1("Welcome"))).withDocumentTitle("Tessera"),
                SiteRoute.of("/guide", "Installation guide", main(h1("Install")))
                    .withDescription("Set up Tessera")
                    .withLabel("Install")
                    .withGroup("Guides"),
                SiteRoute.notFound("Page not found", main(h1("Nothing here"))))
            .withLayout((_, _) -> main().text("Replaced"))
            .withTitleSuffix(" | Replaced")
            .withLayout(SiteDefinitionTest::framed)
            .withTitleSuffix(" | Tessera");

    var pages =
        Compiler.forSite().compile(site).pages().values().stream()
            .map(page -> Jsoup.parse(page.html()));

    assertThat(pages)
        .extracting(
            Document::title,
            page -> page.select("nav a").eachText(),
            page -> page.select("nav [aria-current]").attr("href"),
            page -> page.select("main h1").text())
        .containsExactly(
            tuple("Tessera", List.of("Home", "Install"), "/", "Welcome"),
            tuple("Installation guide | Tessera", List.of("Home", "Install"), "/guide/", "Install"),
            tuple("Page not found | Tessera", List.of("Home", "Install"), "", "Nothing here"));
    var guide = site.route("/guide").orElseThrow();
    assertThat(guide.search().title()).isEqualTo("Installation guide");
    assertThat(guide.search().category()).isEqualTo("Guides");
    assertThat(guide.searchDescription()).isEqualTo("Set up Tessera");
  }

  /// `page` below a menu of the visible `pages` that marks the current one.
  private static Content framed(SiteRoute page, List<SiteRoute> pages) {
    var menu = nav().ariaLabel("Pages");
    pages.stream()
        .filter(other -> other.navigation().visible())
        .forEach(other ->
            menu.child(
                a(other.path(), other.navigation().label())
                    .onlyIf(other == page, link -> link.ariaCurrent(AriaCurrent.PAGE))));
    return fragment(menu, page.document().body());
  }

  @ParameterizedTest
  @ValueSource(strings = {"/guide//", "/a//b", "/a/../b", "/a?b"})
  @DisplayName("a route path that names no file is rejected when the route is created")
  void rejectsInvalidRoutePaths(String path) {
    var document = documentationRoutes().getFirst().document();

    assertThatIllegalArgumentException().isThrownBy(() -> SiteRoute.of(path, document));
  }

  @Test
  @DisplayName("a site needs a route, and its base URL must be absolute and without a query")
  void rejectsInvalidSettings() {
    var site = SiteDefinition.of(documentationRoutes());

    assertThatIllegalArgumentException().isThrownBy(() -> SiteDefinition.of());
    assertThatIllegalArgumentException()
        .isThrownBy(() -> site.withBaseUrl(URI.create("https://example.com/docs?lang=en")));
  }
}
