package example;

import dev.nthings.tessera.browser.event.AnimationEvent;
import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.event.Events;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.browser.event.TransitionEvent;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Animatable;
import dev.nthings.tessera.css.Animation;
import dev.nthings.tessera.css.CssDuration;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Easing;
import dev.nthings.tessera.css.Keyframes;
import dev.nthings.tessera.css.Media;
import dev.nthings.tessera.css.Transition;
import dev.nthings.tessera.css.Translation;
import java.util.function.Consumer;

public class Motion {
  private final ElementRef badge = ElementRef.scoped("badge");
  private boolean motionSafe;
  private boolean playing;
  private boolean shifted;
  private int rewards;

  private void claim(BrowserRoot root) {
    if (!playing) {
      playing = true;
      shifted = !shifted;
      // Either or both effects may have been skipped.
      root.services().afterRender(() -> settle(root));
    }
  }

  private void settle(BrowserRoot root) {
    if (!playing) return;
    var services = root.services();
    if (motionSafe && (services.element(badge).animating(Keyframes.SCALE_IN)
        || services.element(badge).transitioning(Animatable.TRANSLATE))) return;
    playing = false;
    rewards++;
    root.invalidate();
  }

  private TagElement view(Runnable claim, Runnable settle) {
    var slide = Transition.of(CssDuration.ms(500), Easing.easeOut(), Animatable.TRANSLATE);
    var label = Elements.div("Rewards " + rewards).id(badge)
        .translate(Translation.x(CssLength.rem(shifted ? 1 : 0)))
        .transition(slide.whenMotionSafe());
    if (playing) {
      label.animation(Animation.of(Keyframes.SCALE_IN, CssDuration.ms(350), Easing.easeOut()));
    }
    Consumer<AnimationEvent> animation = event -> {
      if (event.matches(Keyframes.SCALE_IN)) settle.run();
    };
    Consumer<TransitionEvent> transition = event -> {
      if (event.matches(Animatable.TRANSLATE)) settle.run();
    };
    return Elements.section()
        .child(LiveElement.of(label)
            .on(Events.ANIMATIONEND, animation)
            .on(Events.ANIMATIONCANCEL, animation)
            .on(Events.TRANSITIONEND, transition)
            .on(Events.TRANSITIONCANCEL, transition))
        .child(Elements.button("Claim").onClick(claim));
  }

  public BrowserRoot mount(String hostId) {
    return BrowserRoot.mount(hostId, context -> {
      var root = context.root();
      return view(() -> claim(root), () -> settle(root))
          .child(Live.effect("motion", services -> {
            motionSafe = services.matchesMedia(Media.MOTION_SAFE);
            services.onMediaChange(Media.MOTION_SAFE, safe -> {
              motionSafe = safe;
              if (!safe) settle(root);
            });
          }));
    });
  }

  public static void main(String[] args) {
    var example = new Motion();
    example.playing = true;
    example.view(() -> {}, () -> example.rewards++).intoElement();
    assert example.rewards == 0;
  }
}
