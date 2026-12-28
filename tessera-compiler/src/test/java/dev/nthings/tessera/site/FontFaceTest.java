package dev.nthings.tessera.site;

import static dev.nthings.tessera.core.Elements.main;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.support.Diagnostics;
import java.util.List;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("FontFace")
class FontFaceTest {

  private static final Asset INTER = Asset.of("/fonts/inter.woff2", new byte[] {1, 2, 3});
  private static final Asset INTER_ITALIC =
      Asset.of("/fonts/inter-italic.woff2", new byte[] {4, 5, 6});

  private static CompiledSite site() {
    return Compiler.forSite()
        .compile(
            SiteDefinition.of(
                    SiteRoute.of("/", PageDocument.of("Home", main().text("Home"))),
                    SiteRoute.of("/about", PageDocument.of("About", main().text("About"))))
                .withFonts(
                    List.of(
                        FontFace.of("Inter", INTER).withWeight(100, 900).withPreload(),
                        FontFace.of("Inter", INTER_ITALIC).withWeight(400).withItalic())));
  }

  @Test
  @DisplayName("the stylesheet declares each face with swap display")
  void declaresFaces() {
    assertThat(site().css())
        .startsWith(
            "@font-face{font-family:\"Inter\";src:url(\"/fonts/inter.woff2\");"
                + "font-weight:100 900;font-style:normal;font-display:swap}"
                + "@font-face{font-family:\"Inter\";src:url(\"/fonts/inter-italic.woff2\");"
                + "font-weight:400;font-style:italic;font-display:swap}");
  }

  @Test
  @DisplayName("a face with a width axis declares the widths it covers")
  void declaresWidths() {
    var site =
        Compiler.forSite()
            .compile(
                SiteDefinition.of(SiteRoute.of("/", PageDocument.of("Home", main().text("Home"))))
                    .withFonts(List.of(FontFace.of("Inter", INTER).withStretch(37.5, 250))));

    assertThat(site.css()).contains("font-style:normal;font-stretch:37.5% 250%;font-display:swap");
  }

  @Test
  @DisplayName("widths must be finite, nonnegative and run low to high")
  void rejectsInvalidWidths() {
    var face = FontFace.of("Inter", INTER);

    assertThatThrownBy(() -> face.withStretch(-1, 100))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> face.withStretch(100, Double.POSITIVE_INFINITY))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> face.withStretch(Double.NaN, 100))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> face.withStretch(110, 100))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("the site publishes each font file at its path")
  void publishesFiles() {
    var files = site().assets();

    assertThat(files).containsKeys("/fonts/inter.woff2", "/fonts/inter-italic.woff2");
    assertThat(files.get("/fonts/inter.woff2").content()).containsExactly(1, 2, 3);
  }

  @Test
  @DisplayName("every page preloads only the preloaded faces, before the stylesheet")
  void preloadsOnEveryPage() {
    for (var html : site().pages().values()) {
      var preloads = Jsoup.parse(html).head().select("link[rel=preload][as=font]");
      assertThat(preloads).hasSize(1);
      assertThat(preloads.getFirst().attr("href")).isEqualTo("/fonts/inter.woff2");
      assertThat(preloads.getFirst().attr("type")).isEqualTo("font/woff2");
      assertThat(preloads.getFirst().hasAttr("crossorigin")).isTrue();
      assertThat(html.indexOf("rel=\"preload\"")).isLessThan(html.indexOf("stylesheet"));
    }
  }

  @Test
  @DisplayName("a font file that shares a path with another file is reported")
  void reportsCollisions() {
    var site =
        SiteDefinition.of(SiteRoute.of("/", PageDocument.of("Home", main().text("Home"))))
            .withAssets(List.of(INTER))
            .withFonts(List.of(FontFace.of("Inter", INTER)));

    assertThat(Diagnostics.rules(() -> Compiler.forSite().compile(site)))
        .contains("file-path-collision");
  }

  @Test
  @DisplayName("a blank family is rejected")
  void rejectsBlankFamily() {
    assertThatThrownBy(() -> FontFace.of(" ", INTER)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("weights must lie within 1 to 1000, and a range must run low to high")
  void rejectsInvalidWeights() {
    var face = FontFace.of("Inter", Asset.of("/fonts/inter.woff2", new byte[] {1}));

    assertThatThrownBy(() -> face.withWeight(0)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> face.withWeight(100, 1001))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> face.withWeight(900, 100))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
