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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("FontFace")
class FontFaceTest {

  private static final Asset INTER = Asset.of("/fonts/inter.woff2", new byte[] {1, 2, 3});
  private static final Asset INTER_ITALIC =
      Asset.of("/fonts/inter-italic.woff2", new byte[] {4, 5, 6});

  @Test
  void standaloneFontFollowsThePublicationMode() {
    var page = PageDocument.of("Proof", main().text("Sample"));
    var face = FontFace.of("Inter", INTER).withWeight(100, 900).withPreload(INTER);
    var inline = Compiler.forPage().compile(page, face);
    assertThat(inline.html())
        .contains("data:font/woff2;base64,AQID", "font-weight:100 900")
        .doesNotContain("/fonts/inter.woff2");
    assertThat(inline.assets()).isEmpty();
    var linked = Compiler.forSite().compile(page, face);
    assertThat(linked.assets()).contains(INTER);
    assertThat(linked.css()).contains("/fonts/inter.woff2").doesNotContain("data:font");
    assertThat(Jsoup.parse(linked.html()).select("link[as=font]").eachAttr("href"))
        .containsExactly("/fonts/inter.woff2");
  }

  private static CompiledSite site() {
    return Compiler.forSite()
        .compile(
            SiteDefinition.of(
                    SiteRoute.of("/", PageDocument.of("Home", main().text("Home"))),
                    SiteRoute.of("/about", PageDocument.of("About", main().text("About"))))
                .withFonts(
                    List.of(
                        FontFace.of("Inter", INTER).withWeight(100, 900).withPreload(INTER),
                        FontFace.of("Inter", INTER_ITALIC).withWeight(400).withItalic())));
  }

  @Test
  @DisplayName("script coverage belongs to each face and file fallback follows author order")
  void declaresFaces() {
    var backup = Asset.of("/fonts/100% Regular.ttf", new byte[] {7, 8});
    var family = FontFace.of("Inter", INTER, backup).withWeight(100, 900);
    var compiled =
        Compiler.forSite()
            .compile(
                SiteDefinition.of(SiteRoute.of("/", PageDocument.of("Home", main().text("Home"))))
                    .withAssets(backup)
                    .withFonts(
                        family.withUnicodeRange("u+0-ff", "U+20AC").withPreload(backup),
                        family.withUnicodeRange("U+4??").withItalic().withPreload(backup)));
    var css = compiled.css("/");
    assertThat(css)
        .contains(
            "src:url(\"/fonts/inter.woff2\") format(\"woff2\"),url(\"/fonts/100%25%20Regular.ttf\")"
                + " format(\"truetype\")")
        .contains(
            "font-weight:100 900;font-style:normal;unicode-range:U+0-FF,U+20AC;font-display:swap")
        .contains("font-style:italic;unicode-range:U+4??;font-display:swap");
    assertThat(compiled.assets())
        .containsEntry("/fonts/100% Regular.ttf", backup)
        .containsEntry("/fonts/inter.woff2", INTER);
    var links = Jsoup.parse(compiled.page("/").html()).select("link[as=font]");
    assertThat(links.eachAttr("href")).containsExactly("/fonts/100%25%20Regular.ttf");
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "U+110000",
        "U+FF-0",
        "U+1-110000",
        "U+12??FF",
        "U+2?????",
        "U+00?????",
        "U+4??-5FF",
        "U+",
        "U+42;src:url(elsewhere)"
      })
  void rejectsInvalidRanges(String range) {
    assertThatThrownBy(() -> FontFace.of("Inter", INTER).withUnicodeRange(range))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejectsUnrelatedPreload() {
    assertThatThrownBy(() -> FontFace.of("Inter", INTER).withPreload(INTER_ITALIC))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("a face with a width axis declares the widths it covers")
  void declaresWidths() {
    var site =
        Compiler.forSite()
            .compile(
                SiteDefinition.of(SiteRoute.of("/", PageDocument.of("Home", main().text("Home"))))
                    .withFonts(List.of(FontFace.of("Inter", INTER).withStretch(37.5, 250))));

    assertThat(site.css("/"))
        .contains("font-style:normal;font-stretch:37.5% 250%;font-display:swap");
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
  @DisplayName("every page preloads only the preloaded faces, before the stylesheet")
  void preloadsOnEveryPage() {
    for (var page : site().pages().values()) {
      var html = page.html();
      var preloads = Jsoup.parse(html).head().select("link[rel=preload][as=font]");
      assertThat(preloads).hasSize(1);
      assertThat(preloads.getFirst().attr("href")).isEqualTo("/fonts/inter.woff2");
      assertThat(preloads.getFirst().attr("type")).isEqualTo("font/woff2");
      assertThat(preloads.getFirst().hasAttr("crossorigin")).isTrue();
      assertThat(html.indexOf("rel=\"preload\"")).isLessThan(html.indexOf("stylesheet"));
    }
  }

  @Test
  @DisplayName("different font content at one path is rejected")
  void reportsCollisions() {
    var site =
        SiteDefinition.of(SiteRoute.of("/", PageDocument.of("Home", main().text("Home"))))
            .withAssets(Asset.of("/fonts/inter.woff2", new byte[] {9}))
            .withFonts(FontFace.of("Inter", INTER));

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
    assertThat(css(face.withWeight(1))).contains("font-weight:1;");
    assertThat(css(face.withWeight(1000, 1000))).containsPattern("font-weight:1000( 1000)?;");
  }

  @ParameterizedTest
  @ValueSource(strings = {"U+0-10FFFF", "U+10????", "U+10FFFF", "U+A-A", "U+000041"})
  @DisplayName("a range may reach the last code point")
  void acceptsRangeLimits(String range) {
    assertThat(css(FontFace.of("Inter", INTER).withUnicodeRange(range)))
        .contains("unicode-range:" + range + ";");
  }

  private static String css(FontFace face) {
    return Compiler.forSite()
        .compile(
            SiteDefinition.of(SiteRoute.of("/", PageDocument.of("Home", main().text("Home"))))
                .withFonts(face))
        .css("/");
  }
}
