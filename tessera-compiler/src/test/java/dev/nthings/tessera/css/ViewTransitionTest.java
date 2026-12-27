package dev.nthings.tessera.css;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.main;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalStateException;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.compiler.PageDocument;
import dev.nthings.tessera.core.Scope;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.TransitionKey;
import dev.nthings.tessera.core.ViewContext;
import org.junit.jupiter.api.Test;

class ViewTransitionTest {
  @Test
  void clippedSnapshotsShareABlendModeAndExposeTheRootBackdrop() {
    var scheme =
        ViewTransition.root()
            .during("color-scheme")
            .backdrop(CssColor.srgb(0xc6e96b))
            .mixBlendMode(BlendMode.NORMAL);
    var css =
        Compiler.forPage()
            .withDocumentStyles(scheme)
            .compile(PageDocument.of("Home", main(p("Home"))))
            .css();
    var prefix = ":root:active-view-transition-type(color-scheme)::view-transition";
    assertThat(css)
        .contains(
            Media.MOTION_SAFE.prelude()
                + "{"
                + prefix
                + "{background:#c6e96b}"
                + prefix
                + "-old(root){mix-blend-mode:normal !important}"
                + prefix
                + "-new(root){mix-blend-mode:normal !important}}");
    assertThatIllegalStateException()
        .isThrownBy(
            () -> ViewTransition.forKey(TransitionKey.of("hero")).backdrop(CssColor.white()));
  }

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
                + "{:root:active-view-transition-type(color-scheme)::view-transition-new(root){animation:tessera-fade-in 180ms ease both}"
                + ":root::view-transition-group(hero){animation-duration:400ms;animation-timing-function:linear}"
                + ":root::view-transition-new(hero){animation-duration:400ms;animation-timing-function:linear}"
                + ":root::view-transition-old(hero){animation:tessera-fade-in 180ms ease both, tessera-fade-in 180ms ease forwards;animation-delay:0ms, calc(180ms)}}");
  }

  @Test
  void componentScopesRejectViewTransitions() {
    var root = ViewTransition.root().timing(CssDuration.ms(180), Easing.ease());
    assertThatIllegalStateException().isThrownBy(() -> renderMain(new Panel(root)));
    assertThatIllegalStateException()
        .isThrownBy(() -> renderMain(new Panel(scope -> scope.on(Media.MOTION_SAFE, root))))
        .withMessageContaining("Compiler.withDocumentStyles");
  }

  private record Panel(ScopeBlock styles) implements Scope {
    @Override
    public void configureScope(ScopeStyle scope) {
      styles.configure(scope);
    }

    @Override
    public TagElement expand(ViewContext context) {
      return div().text("Panel");
    }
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
