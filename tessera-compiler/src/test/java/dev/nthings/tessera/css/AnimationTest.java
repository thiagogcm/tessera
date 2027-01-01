package dev.nthings.tessera.css;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalStateException;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import org.junit.jupiter.api.Test;

class AnimationTest {
  private static final Animation FADE =
      Animation.of(Keyframes.FADE_IN, CssDuration.ms(200), Easing.ease());

  @Test
  void discreteFramesKeepTheLastValueAtEachOffset() {
    var blink =
        Keyframes.named("blink")
            .start(s -> s.opacity(1))
            .at(50, s -> s.opacity(0.6))
            .at(50, s -> s.opacity(0))
            .end(s -> s.opacity(1));
    var page =
        renderMain(div().animation(Animation.of(blink, CssDuration.ms(800), Easing.steps(1))));
    assertThat(page.css())
        .contains("steps(1)", "50%{opacity:0}")
        .doesNotContain("50%{opacity:0.6}");
    assertThatIllegalArgumentException().isThrownBy(() -> Easing.steps(0));
  }

  @Test
  void scopesSiblingScrollersAndKeepsAnimationColumnsAligned() {
    var track = ScrollTimeline.named("track");
    var named =
        Animation.scrollProgress(Keyframes.FADE_IN, track).range(25, 75).fill(Animation.Fill.BOTH);
    var page =
        renderMain(
            div(div().scrollTimeline(track, TimelineAxis.INLINE), div().animation(FADE, named))
                .timelineScope(track, ScrollTimeline.named("notes")));
    assertThat(page.css())
        .contains(
            "timeline-scope:--track, --notes",
            "scroll-timeline:--track inline",
            "animation-timeline:auto, --track",
            "animation-range:normal, 25% 75%");
    assertThatIllegalArgumentException().isThrownBy(() -> ScrollTimeline.named("--track"));
    assertThatIllegalStateException().isThrownBy(() -> named.along(TimelineAxis.BLOCK));
    assertThatIllegalStateException().isThrownBy(() -> named.then(FADE));
    assertThatIllegalStateException().isThrownBy(() -> named.delay(CssDuration.ms(5)));
  }

  @Test
  void boundsStayWithTheirTimeline() {
    var panel =
        Animation.nearestScroll(Keyframes.FADE_IN)
            .range(12.5, 75)
            .along(TimelineAxis.INLINE)
            .fill(Animation.Fill.BOTH);
    var view =
        Animation.viewProgress(Keyframes.FADE_OUT, Animation.ViewPhase.EXIT_CROSSING, 20, 95);
    var page = renderMain(div().animation(panel, FADE, view));
    assertThat(page.ruleOf(page.element("main > div")))
        .contains("animation-timeline:scroll(nearest inline), auto, view(block)")
        .contains("animation-range:12.5% 75%, normal, exit-crossing 20% exit-crossing 95%");
  }

  @Test
  void boundsMustSurviveCssRoundingAndNeedAScrollTimeline() {
    var root = Animation.scrollProgress(Keyframes.FADE_IN);
    assertThatIllegalArgumentException().isThrownBy(() -> root.range(51, 50));
    assertThatIllegalArgumentException().isThrownBy(() -> root.range(12, 12.0001));
    assertThatIllegalArgumentException().isThrownBy(() -> root.range(Double.NaN, 50));
    assertThatIllegalArgumentException()
        .isThrownBy(
            () -> Animation.viewProgress(Keyframes.FADE_UP, Animation.ViewPhase.ENTRY, 0, 110));
    assertThatIllegalStateException().isThrownBy(() -> FADE.range(0, 70));
  }

  @Test
  void returnJourneyMirrorsIntermediateOffsetsAndKeepsTheOriginal() {
    var pulse = Keyframes.FADE_IN.at(12.5, s -> s.opacity(0.25));
    var page =
        renderMain(
            div().animation(Animation.of(pulse, CssDuration.ms(300), Easing.linear())),
            div()
                .animation(
                    Animation.of(
                        pulse.reversed("return-trip"), CssDuration.ms(300), Easing.linear())));
    assertThat(page.css()).contains("12.5%{opacity:0.25}", "87.5%{opacity:0.25}");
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
            "animation:tessera-slide-inline var(--control-feedback-duration) linear,"
                + " tessera-fade-in 200ms ease, tessera-fade-in 200ms ease, tessera-fade-in 200ms"
                + " ease both")
        .contains(
            "animation-delay:0ms, calc(var(--control-feedback-duration) + 50ms),"
                + " calc(var(--control-feedback-duration) + 50ms + 200ms), 0ms");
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
            "animation-delay:calc((sibling-index() - 1) * 60ms), calc((sibling-index() - 1) * 60ms"
                + " + 200ms), 0ms, 0ms")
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
    assertThatIllegalStateException()
        .isThrownBy(() -> Animation.enterViewport(Keyframes.FADE_IN).staggerBySiblingIndex(20));
  }

  @Test
  void loopsAndDirectionStayAlignedAndValidateTimelines() {
    var pulse = FADE.infinite().direction(Animation.Direction.ALTERNATE);
    var twice = FADE.repeat(2).then(FADE.direction(Animation.Direction.REVERSE));
    var scroll = Animation.scrollProgress(Keyframes.FADE_IN).direction(Animation.Direction.REVERSE);
    var page = renderMain(div().animation(pulse, twice, scroll));
    assertThat(page.ruleOf(page.element("main > div")))
        .contains("animation-iteration-count:infinite, 2, 1, 1")
        .contains("animation-direction:alternate, normal, reverse, reverse")
        .contains("animation-delay:0ms, 0ms, calc(200ms * 2), 0ms");

    assertThatIllegalArgumentException().isThrownBy(() -> FADE.repeat(0));
    assertThatIllegalStateException().isThrownBy(() -> FADE.infinite().then(FADE));
    assertThatIllegalStateException()
        .isThrownBy(() -> Animation.scrollProgress(Keyframes.FADE_IN).infinite())
        .withMessageContaining("infinite()");
    assertThatIllegalStateException()
        .isThrownBy(() -> Animation.enterViewport(Keyframes.FADE_IN).repeat(2))
        .withMessageContaining("repeat()");
    assertThatIllegalArgumentException().isThrownBy(() -> FADE.infinite().forSnapshot());
  }

  @Test
  void singleLiteralDelayOmitsCalc() {
    var page = renderMain(div().animation(FADE.delay(CssDuration.ms(40))));
    assertThat(page.ruleOf(page.element("main > div")))
        .contains("animation-delay:40ms")
        .doesNotContain("calc(40ms)");
  }

  @Test
  void sequencesRequireFiniteStepsInEitherOrder() {
    assertThatIllegalStateException().isThrownBy(() -> FADE.then(FADE.infinite()));
    assertThatIllegalStateException().isThrownBy(() -> FADE.then(FADE).infinite());
  }
}
