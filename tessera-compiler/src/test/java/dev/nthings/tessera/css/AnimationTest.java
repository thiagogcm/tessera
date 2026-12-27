package dev.nthings.tessera.css;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalStateException;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import org.junit.jupiter.api.Test;

class AnimationTest {
  private static final Animation FADE =
      Animation.of(Keyframes.FADE_IN, CssDuration.ms(200), Easing.ease());

  @Test
  void returnJourneyMirrorsIntermediateOffsetsAndKeepsTheOriginal() {
    var pulse = Keyframes.FADE_IN.at(12.5, s -> s.opacity(0.25));
    assertThat(pulse.reversed("return-trip").toString())
        .isEqualTo("@keyframes return-trip{0%{opacity:1}87.5%{opacity:0.25}100%{opacity:0}}");
    assertThat(pulse.toString()).contains("12.5%{opacity:0.25}");
  }

  @Test
  void sequencesKeepTokenDurationsAndParallelTracksStartIndependently() {
    var slide =
        Animation.of(Keyframes.SLIDE_INLINE, Tokens.CONTROL_FEEDBACK_DURATION, Easing.linear());
    var sequence = slide.then(FADE.delay(CssDuration.ms(50))).then(FADE);
    var page = renderMain(div().animation(sequence, FADE.fill(Animation.Fill.BOTH)));
    assertThat(page.ruleOf(page.element("main > div")))
        .startsWith(Media.MOTION_SAFE.prelude())
        .contains(
            "animation:tessera-slide-inline var(--control-feedback-duration) linear, tessera-fade-in 200ms ease, tessera-fade-in 200ms ease, tessera-fade-in 200ms ease both")
        .contains(
            "animation-delay:0ms, calc(var(--control-feedback-duration) + 50ms), calc(var(--control-feedback-duration) + 50ms + 200ms), 0ms");
    assertThat(page.css())
        .containsOnlyOnce("@keyframes tessera-fade-in{")
        .containsOnlyOnce("@keyframes tessera-slide-inline{");
  }

  @Test
  void staggerShiftsTheWholeSequenceAndMixedTimelinesStayAligned() {
    var page =
        renderMain(
            div()
                .animation(
                    FADE.then(FADE).staggerBySiblingIndex(60),
                    Animation.leaveViewport(Keyframes.FADE_OUT),
                    Animation.revealOnce(Keyframes.SCALE_IN)));
    assertThat(page.ruleOf(page.element("main > div")))
        .contains(
            "animation-delay:calc((sibling-index() - 1) * 60ms), calc((sibling-index() - 1) * 60ms + 200ms), 0ms, 0ms")
        .contains("animation-timeline:auto, auto, view(block), auto")
        .contains("animation-range:normal, normal, exit 0% exit 100%, normal")
        .contains("animation-trigger:none, none, none, --tessera-reveal play-once");
  }

  @Test
  void sequencesRequireFixedTiming() {
    assertThatIllegalStateException()
        .isThrownBy(() -> FADE.then(Animation.revealOnce(Keyframes.FADE_UP)));
    assertThatIllegalStateException().isThrownBy(() -> FADE.staggerBySiblingIndex(20).then(FADE));
    assertThatIllegalStateException()
        .isThrownBy(() -> Animation.scrollProgress(Keyframes.FADE_IN).delay(CssDuration.ms(20)));
  }
}
