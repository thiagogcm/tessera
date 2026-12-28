package dev.nthings.tessera.site;

import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatThrownBy;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Compiled site")
class CompiledSiteTest {

  @Test
  @DisplayName("route headers retain their order and values when the input maps change")
  void snapshotsRouteHeaders() {
    var home = new LinkedHashMap<String, String>();
    home.put("X-Version", "one");
    home.put("Cache-Control", "no-cache");
    var headers = new LinkedHashMap<String, Map<String, String>>();
    headers.put("/", home);
    var site = siteWith(headers);
    var page = site.page("/");
    var hash = site.hashCode();

    home.put("X-Version", "two");
    headers.clear();

    assertThat(site.headers().get("/").keySet()).containsExactly("X-Version", "Cache-Control");
    assertThat(site.page("/")).isEqualTo(page);
    assertThat(site.hashCode()).isEqualTo(hash);
  }

  @Test
  @DisplayName("neither the route map nor an individual route's headers can be edited")
  void exposesReadOnlyHeaders() {
    var site = siteWith(Map.of("/", new LinkedHashMap<>(Map.of("X-Version", "one"))));

    assertThatThrownBy(() -> site.headers().get("/").put("X-Version", "two"))
        .isInstanceOf(UnsupportedOperationException.class);
    assertThatThrownBy(() -> site.headers().clear())
        .isInstanceOf(UnsupportedOperationException.class);
  }

  private static CompiledSite siteWith(Map<String, Map<String, String>> headers) {
    return new CompiledSite(
        new LinkedHashMap<>(Map.of("/", "<p>Home</p>")),
        "",
        new LinkedHashMap<>(),
        headers,
        new LinkedHashMap<>(),
        Map.of());
  }
}
