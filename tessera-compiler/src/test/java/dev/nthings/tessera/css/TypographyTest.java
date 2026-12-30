package dev.nthings.tessera.css;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import org.junit.jupiter.api.Test;

class TypographyTest {
  @Test
  void derivesATextStyleWithoutChangingItsParent() {
    var display =
        Typography.of(Tokens.FONT_BODY)
            .size(CssLength.fluid(CssLength.rem(2), CssLength.cqi(7.5), CssLength.rem(6)))
            .weight(680)
            .stretch(112.5)
            .lineHeight(1.15)
            .tracking(CssLength.em(-0.018))
            .wrap(TextWrap.BALANCE)
            .opticalSizing(OpticalSizing.AUTO)
            .axes(new OpenType.Axis("GRAD", -15))
            .features(new OpenType.Feature("ss01", 1));
    var headline = display.size(CssLength.rem(2)).weight(600);
    var page = renderMain(div().typography(display), div().styles(headline).fontWeight(500));
    assertThat(page.ruleOf(page.element("main > div:first-child")))
        .contains("font-size:clamp(2rem, 7.5cqi, 6rem)", "font-weight:680");
    assertThat(page.ruleOf(page.element("main > div:last-child")))
        .contains(
            "font-size:2rem",
            "font-weight:500",
            "font-stretch:112.5%",
            "line-height:1.15",
            "letter-spacing:-0.018em",
            "text-wrap:balance",
            "font-optical-sizing:auto",
            "font-variation-settings:\"GRAD\" -15",
            "font-feature-settings:\"ss01\" 1")
        .doesNotContain("clamp", "font-weight:600");
  }

  @Test
  void preservesUnspecifiedPropertiesAndSnapshotsTheArguments() {
    var rest = new OpenType.Feature[] {new OpenType.Feature("liga", 0)};
    var style = Typography.empty().features(new OpenType.Feature("ss01", 1), rest);
    rest[0] = new OpenType.Feature("liga", 1);
    var page = renderMain(div().typography(Typography.LABEL).typography(style));
    assertThat(page.ruleOf(page.element("main > div")))
        .contains("font-weight:600", "font-size:var(--control-font-size)", "\"liga\" 0")
        .doesNotContain("font-stretch");
  }

  @Test
  void rawAndTypedValuesShareTheirPositionAcrossFontResets() {
    var pullQuote =
        Typography.empty()
            .lineHeight(CssLength.px(30))
            .wordSpacing(CssLength.em(-0.1))
            .textIndent(CssLength.pct(-5));
    var page =
        renderMain(
            div("Quote")
                .css("word-spacing", "1em")
                .typography(pullQuote)
                .fontInherit()
                .css("text-indent", "-1em")
                .lineHeight(CssLength.pct(130)));
    assertThat(page.ruleOf(page.element("main > div")))
        .contains("font:inherit", "text-indent:-1em", "word-spacing:-0.1em", "line-height:130%")
        .doesNotContain("word-spacing:1em", "text-indent:-5%", "line-height:30px");
  }

  @Test
  void validatesLiteralSettingsAtConstruction() {
    assertThatIllegalArgumentException().isThrownBy(() -> Typography.empty().weight(1001));
    assertThatIllegalArgumentException().isThrownBy(() -> Typography.empty().lineHeight(-1));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> Typography.empty().lineHeight(CssLength.px(-1)));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> Typography.empty().lineHeight(CssNumber.of(-1)));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> Typography.empty().lineHeight(CssLength.auto()));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> Typography.empty().wordSpacing(CssLength.pct(1)));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> Typography.empty().textIndent(CssLength.auto()));
    assertThatIllegalArgumentException().isThrownBy(() -> Typography.empty().stretch(-1));
  }
}
