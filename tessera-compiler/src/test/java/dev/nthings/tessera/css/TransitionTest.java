package dev.nthings.tessera.css;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import dev.nthings.tessera.support.CssBlocks;
import org.junit.jupiter.api.Test;

class TransitionTest {
  private static final Transition FEEDBACK =
      Transition.of(CssDuration.ms(120), Easing.ease(), Animatable.COLOR, Animatable.OPACITY);

  @Test
  void mixedTransitionsRetainPlainFeedbackAndAlignEveryProperty() {
    var move =
        Transition.of(CssDuration.ms(350), Easing.linear(), Animatable.TRANSLATE)
            .delay(CssDuration.ms(40))
            .whenMotionSafe();
    var hide =
        Transition.of(CssDuration.ms(120), Easing.easeOut(), Animatable.DISPLAY).allowingDiscrete();
    var page = renderMain(div().transition(FEEDBACK, move, hide));
    var rule = page.ruleOf(page.element("main > div"));
    assertThat(rule)
        .startsWith(
            "transition-property:color, opacity, display;transition-duration:120ms, 120ms, 120ms;transition-timing-function:ease, ease, ease-out;transition-delay:0ms;transition-behavior:normal, normal, allow-discrete;");
    assertThat(CssBlocks.block(rule, Media.MOTION_SAFE.prelude() + "{"))
        .isEqualTo(
            "transition-property:color, opacity, translate, display;transition-duration:120ms, 120ms, 350ms, 120ms;transition-timing-function:ease, ease, linear, ease-out;transition-delay:0ms, 0ms, 40ms, 0ms;transition-behavior:normal, normal, normal, allow-discrete");
  }

  @Test
  void aMotionOnlyListExcludesRunningPropertiesWhenTheQueryStopsMatching() {
    var move = Transition.of(CssDuration.ms(350), Easing.linear(), Animatable.TRANSLATE);
    var shared = new Declarations().transition(move.whenMotionSafe());
    var page =
        renderMain(
            div().transition(move.whenMotionSafe()),
            div().on(Media.MOTION_SAFE, style -> style.transition(move)),
            div().transition(FEEDBACK).styles(style -> style.mergeFrom(shared)));

    var guarded = page.ruleOf(page.element("main > div:first-child"));
    assertThat(guarded).startsWith("transition-property:none;" + Media.MOTION_SAFE.prelude());
    assertThat(page.ruleOf(page.element("main > div:nth-child(2)"))).isEqualTo(guarded);
    assertThat(page.ruleOf(page.element("main > div:last-child")))
        .startsWith("transition-property:color, opacity;")
        .doesNotContain("transition-property:none");
  }

  @Test
  void replacementClearsDelaysAndRejectsDuplicateProperties() {
    var page =
        renderMain(div().transition(FEEDBACK.delay(CssDuration.ms(50))).transition(FEEDBACK));
    assertThat(page.ruleOf(page.element("main > div"))).contains("transition-delay:0ms");
    assertThatIllegalArgumentException()
        .isThrownBy(() -> div().transition(FEEDBACK, FEEDBACK.whenMotionSafe()));
  }

  @Test
  void aStateDropsTheDelayAndDiscreteBehaviorOfTheRestingStyle() {
    var resting = FEEDBACK.delay(CssDuration.ms(50)).allowingDiscrete();
    var page = renderMain(div().transition(resting).on(State.HOVER, s -> s.transition(FEEDBACK)));
    var hover =
        CssBlocks.block(page.ruleOf(page.element("main > div")), State.HOVER.prelude() + "{");
    assertThat(hover).endsWith("transition-delay:0ms;transition-behavior:normal");
  }

  @Test
  void groupAlternativesShareASelectorRegardlessOfOrder() {
    var row = Group.named("row");
    var page =
        renderMain(
            div()
                .group(row)
                .child(
                    div()
                        .on(row.anyOf(State.HOVER, State.FOCUS_WITHIN), s -> s.opacity(1))
                        .on(
                            row.anyOf(State.FOCUS_WITHIN, State.HOVER, State.HOVER),
                            s -> s.opacity(0.75))));
    assertThat(page.ruleOf(page.element("main > div > div")))
        .isEqualTo(
            ":where(.g-row:is("
                + State.selector(State.HOVER)
                + ", :focus-within)) &{opacity:0.75}");
  }
}
