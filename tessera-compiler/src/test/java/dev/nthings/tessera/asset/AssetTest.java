package dev.nthings.tessera.asset;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@DisplayName("Asset")
class AssetTest {

  @ParameterizedTest
  @CsvSource({
    "/demo/index.HTML, text/html; charset=utf-8, text/html; charset=utf-8",
    "/logo.svg, image/svg+xml, image/svg+xml",
    "/tour.mp4, video/mp4, video/mp4",
    "/_redirects, application/octet-stream, text/plain; charset=utf-8",
    "/a.b/notes, application/octet-stream, text/plain; charset=utf-8"
  })
  @DisplayName("the extension gives the content type, and text without a known one is plain text")
  void infersContentType(String path, String binary, String text) {
    assertThat(Asset.of(path, new byte[0]).contentType()).isEqualTo(binary);
    assertThat(Asset.text(path, "").contentType()).isEqualTo(text);
  }
}
