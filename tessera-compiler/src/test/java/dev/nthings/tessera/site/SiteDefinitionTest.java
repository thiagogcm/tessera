package dev.nthings.tessera.site;

import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;
import static dev.nthings.tessera.support.SiteFixtures.documentationRoutes;

import dev.nthings.tessera.asset.Asset;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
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
        .map(route -> route.navigation().title())
        .hasValue("Getting Started");
    assertThat(site.route("/missing")).isEmpty();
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
