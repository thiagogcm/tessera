package dev.nthings.tessera.compiler;

import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;
import static dev.nthings.tessera.support.SiteFixtures.documentationRoutes;

import java.net.URI;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("SiteDefinition")
class SiteDefinitionTest {

  @Test
  @DisplayName("finds a route by its normalized path, and nothing at an unregistered one")
  void findsRouteByNormalizedPath() {
    var site = SiteDefinition.of(documentationRoutes());

    assertThat(site.route("guide/"))
        .map(route -> route.navigation().title())
        .hasValue("Getting Started");
    assertThat(site.route("/missing")).isEmpty();
  }

  @Test
  @DisplayName("a site needs a route, and its base URL must be an absolute origin")
  void rejectsInvalidSettings() {
    var site = SiteDefinition.of(documentationRoutes());

    assertThatIllegalArgumentException().isThrownBy(() -> SiteDefinition.of());
    assertThatIllegalArgumentException()
        .isThrownBy(() -> site.withBaseUrl(URI.create("https://example.com/docs")));
  }
}
