package dev.nthings.tessera.css;

import static dev.nthings.tessera.core.Elements.main;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.compiler.PageDocument;
import dev.nthings.tessera.core.TransitionKey;
import org.junit.jupiter.api.Test;

class ViewTransitionTest {
  @Test
  void snapshotRulesUseTheMotionGuardAndRegisterTheirKeyframes() {
    var fade = Animation.of(Keyframes.FADE_IN, CssDuration.ms(180), Easing.ease());
    var css =
        Compiler.forPage()
            .withDocumentStyles(document ->
                document
                    .viewTransition(ViewTransition.root().during("color-scheme").incoming(fade))
                    .viewTransition(
                        ViewTransition.forKey(TransitionKey.of("hero"))
                            .timing(CssDuration.ms(400), Easing.linear())
                            .outgoing(fade.then(fade))))
            .compile(PageDocument.of("Home", main(p("Home"))))
            .css();
    assertThat(css)
        .containsOnlyOnce("@keyframes tessera-fade-in{")
        .contains(
            Media.MOTION_SAFE.prelude()
                + "{:root:active-view-transition-type(color-scheme)::view-transition-new(root){animation:tessera-fade-in 180ms ease}"
                + ":root::view-transition-group(hero){animation-duration:400ms;animation-timing-function:linear}"
                + ":root::view-transition-new(hero){animation-duration:400ms;animation-timing-function:linear}"
                + ":root::view-transition-old(hero){animation:tessera-fade-in 180ms ease, tessera-fade-in 180ms ease;animation-delay:0ms, calc(180ms)}}");
  }

  @Test
  void selectorsAreValidatedAndSnapshotsCannotDependOnScroll() {
    assertThatIllegalArgumentException().isThrownBy(() -> ViewTransition.root().during("type){}"));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> ViewTransition.root().during("-ua-example"));
    assertThatIllegalArgumentException()
        .isThrownBy(
            () -> ViewTransition.root().incoming(Animation.enterViewport(Keyframes.FADE_UP)));
  }
}
