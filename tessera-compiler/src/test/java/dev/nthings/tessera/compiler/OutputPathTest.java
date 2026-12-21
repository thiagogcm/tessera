package dev.nthings.tessera.compiler;

import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("OutputPath")
class OutputPathTest {

  @ParameterizedTest
  @ValueSource(strings = {"/", "/guide", "/guide/", "/assets/manual v1.pdf", "/café", "/a..b.js"})
  @DisplayName("accepts exact root-relative paths")
  void acceptsExactPaths(String path) {
    assertThat(OutputPath.of(path).value()).isEqualTo(path);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "",
        "guide",
        "//guide",
        "/a//b",
        "/./a",
        "/a/.",
        "/a/../b",
        "/a\\b",
        "/a?b",
        "/a#b",
        "/a*",
        "/a\u0000b",
        "/a\nb"
      })
  @DisplayName("rejects relative, empty, dot and special segments")
  void rejectsInexactPaths(String path) {
    assertThatIllegalArgumentException().isThrownBy(() -> OutputPath.of(path));
  }

  @Test
  @DisplayName("lists the directories that hold a path, outermost first")
  void listsParents() {
    assertThat(OutputPath.of("/a/b/c.js").parents())
        .containsExactly(OutputPath.of("/a"), OutputPath.of("/a/b"));
    assertThat(OutputPath.of("/a").parents()).isEmpty();
  }

  @Test
  @DisplayName("normalizes route paths before checking them")
  void normalizesRoutes() {
    assertThat(OutputPath.route(" guide/ ")).isEqualTo(OutputPath.of("/guide"));
    assertThat(OutputPath.route("/")).isEqualTo(OutputPath.of("/"));
  }
}
