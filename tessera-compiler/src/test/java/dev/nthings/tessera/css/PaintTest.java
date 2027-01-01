package dev.nthings.tessera.css;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class PaintTest {
  private static final CssColor WHITE = CssColor.white();
  private static final CssColor CLEAR = CssColor.transparent();
  private static final ImageLayer BASE = ImageLayer.of(CssImage.solid(WHITE));

  @Test
  void aFallbackColorPreservesTheImageInEitherOrder() {
    var gradient = CssImage.solid(CLEAR);
    for (var box :
        List.of(
            div().bg(WHITE).backgroundImage(gradient), div().backgroundImage(gradient).bg(WHITE))) {
      assertThat(renderMain(box).css())
          .contains(
              "background-color:#ffffff",
              "background-image:linear-gradient(transparent, transparent)");
    }
  }

  @Test
  void independentLayersOverOneFill() {
    var stripe =
        CssImage.repeatingLinearGradient(
            90,
            new CssImage.Stop(WHITE, CssLength.zero()),
            new CssImage.Stop(CLEAR, CssLength.px(4)));
    var layers =
        new ArrayList<>(
            List.of(
                BASE.box(ImageLayer.Box.PADDING_BOX),
                ImageLayer.of(stripe)
                    .at(CssLength.pct(10), CssLength.zero())
                    .size(CssLength.rem(2), CssLength.rem(1))
                    .repeat(ImageLayer.Repeat.REPEAT_X)));
    var paint = new Background(CLEAR, layers);
    layers.clear();
    var page = renderMain(div().background(paint).shadow(Shadow.ring(CssLength.px(2), WHITE)));
    assertThat(page.ruleOf(page.element("main > div")))
        .contains(
            "background:linear-gradient(#ffffff, #ffffff) center / auto no-repeat padding-box,"
                + " repeating-linear-gradient(90deg, #ffffff 0px, transparent 4px) 10% 0px / 2rem"
                + " 1rem repeat-x transparent",
            "box-shadow:0px 0px 0px 2px #ffffff");
    assertThat(BASE.toCss()).doesNotContain("padding-box");
    assertThatIllegalArgumentException().isThrownBy(() -> Background.over(WHITE));
  }

  @Test
  void aLayerHoldsOneImage() {
    var stack = CssImage.of(CssImage.solid(WHITE), CssImage.solid(CLEAR));
    assertThatIllegalArgumentException().isThrownBy(() -> ImageLayer.of(stack));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> ImageLayer.of(CssImage.lightDark(stack, CssImage.none())));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> ImageLayer.of(CssImage.lightDark(CssImage.none(), stack)));
  }

  @Test
  void imagePairsCoverBothSchemesLayerByLayer() {
    var day = CssImage.solid(WHITE);
    var night = CssImage.solid(CLEAR);
    var pair = CssImage.lightDark(day, night);
    assertThat(pair.toCss())
        .isEqualTo(
            "light-dark(linear-gradient(#ffffff, #ffffff),"
                + " linear-gradient(transparent, transparent))");
    // Layers that do not depend on the scheme stay plain, and the shorter side ends in `none`.
    assertThat(CssImage.of(CssImage.none(), pair).toCss()).isEqualTo("none, " + pair.toCss());
    assertThat(CssImage.lightDark(CssImage.of(day, CssImage.of(day, night)), night).toCss())
        .isEqualTo(
            pair.toCss()
                + ", light-dark("
                + day.toCss()
                + ", none), light-dark("
                + night.toCss()
                + ", none)");
  }

  @Test
  void supportsOffCenterAndAngularGradients() {
    var radial =
        CssImage.radialGradient(
            CssImage.Shape.ELLIPSE,
            CssImage.Extent.FARTHEST_CORNER,
            CssLength.pct(15),
            CssLength.pct(80),
            new CssImage.Stop(WHITE, CssLength.zero()),
            new CssImage.Stop(CLEAR, CssLength.pct(100)));
    assertThat(radial.toCss())
        .isEqualTo(
            "radial-gradient(ellipse farthest-corner at 15% 80%, #ffffff 0px, transparent 100%)");
    assertThat(
            CssImage.conicGradient(
                    -45,
                    new CssImage.AngularStop(WHITE, 0),
                    new CssImage.AngularStop(CLEAR, 180.5),
                    new CssImage.AngularStop(WHITE, 360))
                .toCss())
        .isEqualTo(
            "conic-gradient(from -45deg, #ffffff 0deg, transparent 180.5deg, #ffffff 360deg)");
  }

  @Test
  void resetsShorthandsIncludingAuthoredLonghands() {
    var style =
        new Declarations()
            .css("background-position", "right")
            .css("background-color", "red")
            .background(Background.over(CLEAR, BASE))
            .css("mask-size", "contain")
            .maskComposite(MaskComposite.SUBTRACT)
            .mask(BASE.cover(), BASE.contain())
            .maskComposite(MaskComposite.EXCLUDE);
    assertThat(style.toCssBlockBody())
        .contains(
            "mask:linear-gradient(#ffffff, #ffffff) center / cover no-repeat, "
                + "linear-gradient(#ffffff, #ffffff) center / contain no-repeat",
            "mask-composite:exclude")
        .doesNotContain("subtract", "mask-size", "background-position", "background-color");
    assertThat(style.noMask().bg(WHITE).toCssBlockBody())
        .contains("background:linear-gradient(", "background-color:#ffffff", "mask:none");
  }

  @Test
  void quotesUrlsAndRejectsBlankOnes() {
    assertThat(CssImage.url("a\");}</style>").toCss())
        .startsWith("url(\"")
        .endsWith("\")")
        .doesNotContain("</style>", "\");}");
    assertThatIllegalArgumentException().isThrownBy(() -> CssImage.url(" "));
  }
}
