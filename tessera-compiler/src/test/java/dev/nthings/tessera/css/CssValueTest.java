package dev.nthings.tessera.css;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;
import static dev.nthings.tessera.support.RenderedPage.renderMain;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;

import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("Typed CSS values")
class CssValueTest {

  static Stream<Arguments> serialized() {
    var scrim = CssColor.oklch(0, 0, 0, 0.28);
    return Stream.of(
        argumentSet("rounded decimals", CssLength.rem(0.1 + 0.2), "0.3rem"),
        argumentSet(
            "nested calculation",
            CssLength.pct(20)
                .plus(
                    CssLength.pct(60)
                        .times(CssNumber.property(CustomProperty.named("step-index")))
                        .dividedBy(CssNumber.property(CustomProperty.named("step-total")))),
            "calc(20% + ((60% * var(--step-index)) / var(--step-total)))"),
        argumentSet(
            "drop shadow with spread",
            Shadow.drop(CssLength.px(24), CssLength.px(48), CssLength.px(-12), scrim),
            "0px 24px 48px -12px oklch(0% 0 0 / 0.28)"),
        argumentSet(
            "inset shadow with spread and horizontal offset",
            Shadow.inset(CssLength.zero(), CssLength.px(6), CssLength.px(-2), scrim)
                .offsetX(CssLength.px(3)),
            "inset 3px 0px 6px -2px oklch(0% 0 0 / 0.28)"),
        argumentSet(
            "auto-fit tracks",
            TrackList.autoFit(CssLength.rem(16)),
            "repeat(auto-fit, minmax(min(100%, 16rem), 1fr))"),
        argumentSet(
            "font stack",
            FontStack.of(
                FontStack.Generic.UI_MONOSPACE,
                FontStack.named("SFMono-Regular"),
                FontStack.named("Fira Code"),
                FontStack.Generic.MONOSPACE),
            "ui-monospace,\"SFMono-Regular\",\"Fira Code\",monospace"),
        argumentSet("quoted content", CssContent.text("a\"b"), "\"a\\22 b\""),
        argumentSet(
            "content with backslash and newline", CssContent.text("a\\b\nc"), "\"a\\5c b\\a c\""),
        argumentSet(
            "font name with backslash",
            FontStack.of(FontStack.named("Odd\\Font")),
            "\"Odd\\5c Font\""),
        argumentSet("decorative content", CssContent.decorative("/"), "\"\\2f\" / \"\""),
        argumentSet(
            "content with alternative",
            CssContent.withAlternative(
                CssContent.empty(),
                CssContent.text("Slide "),
                CssContent.counter(Counter.named("item"))),
            "\"\" / \"Slide \" counter(item)"),
        argumentSet(
            "easing token",
            new DesignToken.Easing("ease-settle", Easing.ease()),
            "var(--ease-settle)"),
        argumentSet(
            "edge of a named anchor",
            CssLength.anchor(Anchor.named("picked"), CssLength.AnchorSide.RIGHT)
                .plus(CssLength.px(6)),
            "calc(anchor(--picked right) + 6px)"),
        argumentSet(
            "linear gradient with a hard edge",
            CssImage.linearGradient(
                90,
                new CssImage.Stop(CssColor.srgb(0), CssLength.zero()),
                new CssImage.Stop(CssColor.srgb(0), CssLength.px(1)),
                new CssImage.Stop(CssColor.transparent(), CssLength.px(1))),
            "linear-gradient(90deg, #000000 0px, #000000 1px, transparent 1px)"),
        argumentSet(
            "radial gradient",
            CssImage.radialGradient(
                new CssImage.Stop(CssColor.srgb(0xffffff), CssLength.px(1)),
                new CssImage.Stop(CssColor.transparent(), CssLength.px(1.5))),
            "radial-gradient(circle closest-side, #ffffff 1px, transparent 1.5px)"),
        argumentSet(
            "polygon",
            CssShape.polygon(
                new CssShape.Point(CssLength.zero(), CssLength.zero()),
                new CssShape.Point(CssLength.pct(100), CssLength.zero()),
                new CssShape.Point(CssLength.zero(), CssLength.pct(100))),
            "polygon(0px 0px, 100% 0px, 0px 100%)"),
        argumentSet("opaque sRGB", CssColor.srgb(0x1d4ed8), "#1d4ed8"),
        argumentSet("sRGB with full alpha", CssColor.srgb(0x1d4ed8, 1), "#1d4ed8"),
        argumentSet("sRGB with alpha", CssColor.srgb(0x1d4ed8, 0.5), "rgb(29 78 216 / 0.5)"),
        argumentSet("sRGB with zero alpha", CssColor.srgb(0x000000, 0), "rgb(0 0 0 / 0)"),
        argumentSet(
            "sRGB white with quarter alpha",
            CssColor.srgb(0xffffff, 0.25),
            "rgb(255 255 255 / 0.25)"));
  }

  @ParameterizedTest
  @MethodSource("serialized")
  @DisplayName("a value serializes to the CSS the browser expects")
  void serializesToCss(CssValue value, String css) {
    assertThat(value.toCss()).isEqualTo(css);
  }

  @Test
  @DisplayName("a transition lists its properties and keeps discrete transitions explicit")
  void transitionDeclaresDiscreteBehavior() {
    var page =
        renderMain(
            div()
                .transition(
                    Transition.of(
                            CssDuration.ms(200),
                            Easing.easeOut(),
                            Animatable.OPACITY,
                            Animatable.TRANSLATE)
                        .allowingDiscrete()));

    assertThat(page.css())
        .contains("transition-property:opacity, translate", "transition-behavior:allow-discrete");
  }

  static Stream<Arguments> declarations() {
    StyleBlock grid =
        s ->
            s.backgroundImage(
                    CssImage.linearGradient(
                        0,
                        new CssImage.Stop(CssColor.srgb(0), CssLength.px(1)),
                        new CssImage.Stop(CssColor.transparent(), CssLength.px(1))))
                .backgroundSize(CssLength.rem(1), CssLength.rem(2));
    var layers = "linear-gradient(0deg, #000000 1px, transparent 1px)";
    return Stream.of(
        argumentSet(
            "image over a color",
            (StyleBlock) s -> s.bg(CssColor.srgb(0xffffff)).styles(grid),
            "background:#ffffff;background-image:" + layers + ";background-size:1rem 2rem"),
        argumentSet(
            "a later background clears its image",
            (StyleBlock) s -> s.styles(grid).bg(CssColor.srgb(0xffffff)),
            "background:#ffffff"),
        argumentSet(
            "SVG paint",
            (StyleBlock)
                s ->
                    s.fillNone()
                        .stroke(CssColor.srgb(0))
                        .strokeWidth(CssLength.px(1.5))
                        .strokeDashes(CssLength.px(4), CssLength.px(3))
                        .strokeDashOffset(CssLength.px(2)),
            "fill:none;stroke:#000000;stroke-width:1.5px;stroke-dasharray:4px 3px;"
                + "stroke-dashoffset:2px"),
        argumentSet(
            "fractional font width", (StyleBlock) s -> s.fontStretch(87.5), "font-stretch:87.5%"),
        argumentSet("zero font width", (StyleBlock) s -> s.fontStretch(0), "font-stretch:0%"),
        argumentSet(
            "font width and tracking",
            (StyleBlock) s -> s.fontStretch(114).letterSpacing(CssLength.em(-0.02)),
            "font-stretch:114%;letter-spacing:-0.02em"),
        argumentSet(
            "automatic root gutter",
            (StyleBlock) s -> s.scrollbarGutter(ScrollbarGutter.AUTO),
            "scrollbar-gutter:auto"),
        argumentSet(
            "stable panel gutter",
            (StyleBlock) s -> s.scrollbarGutter(ScrollbarGutter.STABLE),
            "scrollbar-gutter:stable"),
        argumentSet(
            "symmetric gutters",
            (StyleBlock) s -> s.scrollbarGutter(ScrollbarGutter.STABLE_BOTH_EDGES),
            "scrollbar-gutter:stable both-edges"),
        argumentSet(
            "remove the inactive filter",
            (StyleBlock) s -> s.filter(CssFilter.grayscale(1)).filterNone(),
            "filter:none"),
        argumentSet(
            "inherit the surrounding font before overriding its weight",
            (StyleBlock)
                s -> s.fontSize(CssLength.px(12)).lineHeight(2).fontInherit().fontWeight(600),
            "font:inherit;font-weight:600"),
        argumentSet(
            "scrolling",
            (StyleBlock)
                s ->
                    s.scrollPaddingBlockStart(CssLength.rem(5))
                        .scrollMarginBlockEnd(CssLength.rem(1))
                        .scrollbarColor(CssColor.srgb(0), CssColor.transparent()),
            "scroll-margin-block-end:1rem;scroll-padding-block-start:5rem;"
                + "scrollbar-color:#000000 transparent"),
        argumentSet(
            "blending",
            (StyleBlock) s -> s.mixBlendMode(BlendMode.PLUS_LIGHTER).pointerEventsNone(),
            "mix-blend-mode:plus-lighter;pointer-events:none"),
        argumentSet(
            "own alignment",
            (StyleBlock) s -> s.selfStart().verticalAlign(VerticalAlign.TOP),
            "align-self:start;vertical-align:top"),
        argumentSet(
            "long words", (StyleBlock) s -> s.overflowWrapAnywhere(), "overflow-wrap:anywhere"));
  }

  @ParameterizedTest
  @MethodSource("declarations")
  @DisplayName("a declaration compiles to its property")
  void compilesDeclarations(StyleBlock styles, String css) {
    var page = renderMain(div().styles(styles).text("Styled"));

    assertThat(page.ruleOf(page.element("main > div"))).isEqualTo(css);
  }

  @Test
  @DisplayName("content-visibility: auto reserves an intrinsic block size the browser remembers")
  void contentVisibilityAutoReservesSize() {
    var page = renderMain(div().contentVisibilityAuto(CssLength.rem(20)).text("Section"));

    assertThat(page.ruleOf(page.element("main > div")))
        .isEqualTo("content-visibility:auto;contain-intrinsic-block-size:auto 20rem");
  }

  @Test
  @DisplayName("names are validated, not sanitized, and keywords are refused")
  void identifiersAreValidated() {
    for (var name : List.of("1st", "has space", "--dashed", "None", "")) {
      assertThatIllegalArgumentException().isThrownBy(() -> Counter.named(name));
    }
    for (var name : List.of("has space", "--dashed", "")) {
      assertThatIllegalArgumentException()
          .isThrownBy(() -> new DesignToken.Length(name, CssLength.rem(1)));
      assertThatIllegalArgumentException()
          .isThrownBy(() -> new DesignToken.Easing(name, Easing.ease()));
    }
    assertThatIllegalArgumentException()
        .isThrownBy(() -> Container.named("inherit", Container.Type.INLINE_SIZE));
    for (var name : List.of("default", "Reverse", "paused", "both", "ease-in")) {
      assertThatIllegalArgumentException().isThrownBy(() -> Keyframes.named(name));
    }
    for (var name : List.of("and", "or", "Not")) {
      assertThatIllegalArgumentException()
          .isThrownBy(() -> Container.named(name, Container.Type.INLINE_SIZE));
    }
    assertThatIllegalArgumentException().isThrownBy(() -> Anchor.named("--x"));
  }

  @Test
  @DisplayName("malformed values fail at construction")
  void malformedValuesAreRejected() {
    assertThatIllegalArgumentException().isThrownBy(() -> GridPlacement.at(0));
    assertThatIllegalArgumentException().isThrownBy(() -> GridPlacement.span(0));
    assertThatIllegalArgumentException().isThrownBy(() -> CssColor.oklch(50, 0.1, 10, 1.5));
    assertThatIllegalArgumentException().isThrownBy(() -> CssColor.oklch(50, 0.1, 10, Double.NaN));
    assertThatIllegalArgumentException().isThrownBy(() -> CssColor.srgb(-1));
    assertThatIllegalArgumentException().isThrownBy(() -> CssColor.srgb(0x1000000));
    assertThatIllegalArgumentException().isThrownBy(() -> CssColor.srgb(0x1d4ed8, -0.01));
    assertThatIllegalArgumentException().isThrownBy(() -> CssColor.srgb(0x1d4ed8, 1.01));
    assertThatIllegalArgumentException().isThrownBy(() -> CssColor.srgb(0x1d4ed8, Double.NaN));
    assertThatIllegalArgumentException().isThrownBy(() -> CssDuration.ms(-1));
    assertThatIllegalArgumentException().isThrownBy(() -> new TrackList(List.of()));
    assertThatIllegalArgumentException().isThrownBy(() -> new Declarations().fontStretch(-1));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new Declarations().fontStretch(Double.NaN));
    assertThatIllegalArgumentException().isThrownBy(() -> new Declarations().fontWeight(0));
    assertThatIllegalArgumentException().isThrownBy(() -> new Declarations().fontWeight(1001));
    assertThatIllegalArgumentException().isThrownBy(() -> new Declarations().lineHeight(-1));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new Declarations().lineHeight(Double.NaN));
  }

  static Stream<Arguments> validHexColors() {
    return Stream.of(
        argumentSet("3-digit lowercase", "#f0a", "#ff00aa"),
        argumentSet("3-digit uppercase", "#FFF", "#ffffff"),
        argumentSet("3-digit black", "#000", "#000000"),
        argumentSet("4-digit opaque", "#f0af", "#ff00aa"),
        argumentSet("4-digit transparent", "#f0a0", "rgb(255 0 170 / 0)"),
        argumentSet("4-digit translucent", "#f0a8", "rgb(255 0 170 / 0.533)"),
        argumentSet("6-digit lowercase", "#1d4ed8", "#1d4ed8"),
        argumentSet("6-digit uppercase", "#1D4ED8", "#1d4ed8"),
        argumentSet("8-digit opaque", "#1d4ed8ff", "#1d4ed8"),
        argumentSet("8-digit transparent", "#1d4ed800", "rgb(29 78 216 / 0)"),
        argumentSet("8-digit translucent", "#1d4ed880", "rgb(29 78 216 / 0.502)"));
  }

  @ParameterizedTest
  @MethodSource("validHexColors")
  @DisplayName("parseHex accepts 3-, 4-, 6-, and 8-digit CSS hex colors")
  void parsesValidHexColors(String hex, String expectedCss) {
    assertThat(CssColor.parseHex(hex)).map(CssColor::toCss).contains(expectedCss);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "",
        "#",
        "1d4ed8",
        "#12",
        "#12345",
        "#1234567",
        "#123456789",
        "#gggggg",
        "#1d4ed8gg",
        "#f0az",
        " #fff",
        "#fff ",
        "+#fff",
        "#-ff",
        "rgb(0 0 0)"
      })
  @DisplayName("parseHex returns empty without throwing for invalid input")
  void rejectsInvalidHexColors(String invalid) {
    assertThat(CssColor.parseHex(invalid)).isEmpty();
  }

  @Test
  @DisplayName("hex() and srgb(r, g, b[, alpha]) format colors and reject invalid values")
  void hexAndRgbChannelFactories() {
    assertThat(CssColor.hex("#544DFF").toCss()).isEqualTo("#544dff");
    assertThat(CssColor.srgb(84, 77, 255).toCss()).isEqualTo("#544dff");
    assertThat(CssColor.srgb(84, 77, 255, 0.5).toCss()).isEqualTo("rgb(84 77 255 / 0.5)");
    assertThatIllegalArgumentException().isThrownBy(() -> CssColor.hex("nope"));
    assertThatIllegalArgumentException().isThrownBy(() -> CssColor.srgb(-1, 0, 0));
    assertThatIllegalArgumentException().isThrownBy(() -> CssColor.srgb(0, 256, 0));
  }

  @Test
  @DisplayName("filter, transform, shadow, typography, order, color-scheme, and SVG filter tags")
  void newTypedCssAndSvgHelpers() {
    var filter =
        CssFilter.blur(CssLength.px(4))
            .then(CssFilter.brightness(1.1))
            .then(CssFilter.contrast(1.2))
            .then(CssFilter.saturate(1.3))
            .then(CssFilter.grayscale(0.2))
            .then(
                CssFilter.dropShadow(
                    CssLength.px(0), CssLength.px(2), CssLength.px(8), CssColor.hex("#000")));
    assertThat(filter.toCss())
        .isEqualTo(
            "blur(4px) brightness(1.1) contrast(1.2) saturate(1.3) grayscale(0.2)"
                + " drop-shadow(0px 2px 8px #000000)");

    var transform =
        Transform.perspective(CssLength.px(800))
            .then(Transform.rotateX(10))
            .then(Transform.rotateY(-15))
            .then(Transform.skew(2, 3))
            .then(Transform.scale(1.1, 0.9))
            .then(Transform.scaleY(1.2));
    assertThat(transform.toCss())
        .isEqualTo(
            "perspective(800px) rotateX(10deg) rotateY(-15deg) skew(2deg, 3deg)"
                + " scale(1.1, 0.9) scaleY(1.2)");

    var drop =
        Shadow.drop(
            CssLength.px(2),
            CssLength.px(4),
            CssLength.px(8),
            CssLength.px(-1),
            CssColor.hex("#000"));
    var inset =
        Shadow.inset(
            CssLength.px(1),
            CssLength.px(2),
            CssLength.px(3),
            CssLength.px(0),
            CssColor.hex("#fff"));
    assertThat(drop.toCss()).isEqualTo("2px 4px 8px -1px #000000");
    assertThat(inset.toCss()).isEqualTo("inset 1px 2px 3px 0px #ffffff");

    var page =
        dev.nthings.tessera.support.RenderedPage.renderMain(
            dev.nthings.tessera.core.Elements.div()
                .colorScheme(ColorScheme.DARK)
                .order(-1)
                .fontStyle(FontStyle.ITALIC)
                .textTransform(TextTransform.UPPERCASE)
                .textOverflowEllipsis()
                .filter(CssFilter.blur(CssLength.px(2))),
            dev.nthings.tessera.core.Elements.el(dev.nthings.tessera.core.SvgTag.SVG)
                .child(
                    dev.nthings.tessera.core.Elements.el(dev.nthings.tessera.core.SvgTag.DEFS)
                        .child(
                            dev.nthings.tessera.core.Elements.el(
                                    dev.nthings.tessera.core.SvgTag.FILTER)
                                .children(
                                    dev.nthings.tessera.core.Elements.el(
                                        dev.nthings.tessera.core.SvgTag.FE_GAUSSIAN_BLUR),
                                    dev.nthings.tessera.core.Elements.el(
                                        dev.nthings.tessera.core.SvgTag.FE_DROP_SHADOW),
                                    dev.nthings.tessera.core.Elements.el(
                                            dev.nthings.tessera.core.SvgTag.FE_MERGE)
                                        .child(
                                            dev.nthings.tessera.core.Elements.el(
                                                dev.nthings.tessera.core.SvgTag.FE_MERGE_NODE))))));
    assertThat(page.ruleOf(page.element("main > div")))
        .contains("color-scheme:dark")
        .contains("order:-1")
        .contains("font-style:italic")
        .contains("text-transform:uppercase")
        .contains("text-overflow:ellipsis")
        .contains("filter:blur(2px)");
    assertThat(page.html()).contains("<filter>").contains("<feGaussianBlur>");
    assertThatIllegalArgumentException().isThrownBy(() -> CssFilter.brightness(-0.1));
    assertThatIllegalArgumentException().isThrownBy(() -> CssFilter.contrast(Double.NaN));
    assertThatIllegalArgumentException().isThrownBy(() -> CssFilter.saturate(-1));
    assertThatIllegalArgumentException().isThrownBy(() -> CssFilter.grayscale(-0.1));
    assertThatIllegalArgumentException().isThrownBy(() -> CssFilter.grayscale(1.1));
  }

  @Test
  @DisplayName("SVG ElementRef helpers emit scoped url(#...) references")
  void svgElementRefHelpers() {
    var grad = dev.nthings.tessera.core.ElementRef.scoped("halo");
    var clip = dev.nthings.tessera.core.ElementRef.scoped("bounds");
    var mask = dev.nthings.tessera.core.ElementRef.scoped("fade");
    var filter = dev.nthings.tessera.core.ElementRef.scoped("glow");
    var page =
        dev.nthings.tessera.support.RenderedPage.renderMain(
            dev.nthings.tessera.core.Elements.el(dev.nthings.tessera.core.SvgTag.SVG)
                .children(
                    dev.nthings.tessera.core.Elements.el(dev.nthings.tessera.core.SvgTag.DEFS)
                        .children(
                            dev.nthings.tessera.core.Elements.el(
                                    dev.nthings.tessera.core.SvgTag.RADIAL_GRADIENT)
                                .id(grad),
                            dev.nthings.tessera.core.Elements.el(
                                    dev.nthings.tessera.core.SvgTag.CLIP_PATH)
                                .id(clip),
                            dev.nthings.tessera.core.Elements.el(
                                    dev.nthings.tessera.core.SvgTag.MASK)
                                .id(mask),
                            dev.nthings.tessera.core.Elements.el(
                                    dev.nthings.tessera.core.SvgTag.FILTER)
                                .id(filter)),
                    dev.nthings.tessera.core.Elements.el(dev.nthings.tessera.core.SvgTag.CIRCLE)
                        .fill(grad)
                        .stroke(grad)
                        .clipPath(clip)
                        .mask(mask)
                        .filter(filter)));
    assertThat(page.html())
        .contains("fill=\"url(#halo)\"")
        .contains("stroke=\"url(#halo)\"")
        .contains("clip-path=\"url(#bounds)\"")
        .contains("mask=\"url(#fade)\"")
        .contains("filter=\"url(#glow)\"");
  }

  @Test
  @DisplayName(
      "layout, transform-origin, font, animatable, and unitless SVG dash helpers emit valid CSS")
  void uistacksGapHelpers() {
    var page =
        dev.nthings.tessera.support.RenderedPage.renderMain(
            dev.nthings.tessera.core.Elements.div()
                .contents()
                .justifySelfStart()
                .transformOrigin(TransformOrigin.TOP_RIGHT)
                .fontFamily(FontStack.Generic.UI_SANS_SERIF)
                .transition(
                    Transition.of(
                        CssDuration.ms(250), Easing.easeOut(), Animatable.GRID_TEMPLATE_ROWS))
                .strokeDashes(1, 1)
                .strokeDashOffset(0.5),
            dev.nthings.tessera.core.Elements.p()
                .justifySelfCenter()
                .transformOrigin(CssLength.pct(100), CssLength.pct(50)),
            dev.nthings.tessera.core.Elements.span().justifySelfEnd(),
            dev.nthings.tessera.core.Elements.em().justifySelfStretch());

    assertThat(page.ruleOf(page.element("main > div")))
        .contains("display:contents")
        .contains("justify-self:start")
        .contains("transform-origin:top right")
        .contains("font-family:ui-sans-serif")
        .contains("transition-property:grid-template-rows")
        .contains("stroke-dasharray:1 1")
        .contains("stroke-dashoffset:0.5");
    assertThat(page.ruleOf(page.element("main > p")))
        .contains("justify-self:center")
        .contains("transform-origin:100% 50%");
    assertThat(page.ruleOf(page.element("main > span"))).contains("justify-self:end");
    assertThat(page.ruleOf(page.element("main > em"))).contains("justify-self:stretch");
  }

  @Test
  void dashLengthsMustBeFiniteAndNonnegativeButOffsetsCanBeNegative() {
    for (double invalid : new double[] {-1, Double.NaN, Double.POSITIVE_INFINITY}) {
      assertThatIllegalArgumentException().isThrownBy(() -> div().strokeDashes(invalid, 1));
      assertThatIllegalArgumentException().isThrownBy(() -> div().strokeDashes(1, invalid));
    }
    var page = renderMain(div().strokeDashes(0, 1).strokeDashOffset(-1));
    assertThat(page.ruleOf(page.element("main > div")))
        .contains("stroke-dasharray:0 1", "stroke-dashoffset:-1");
  }
}
