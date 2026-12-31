package dev.nthings.tessera.browser.example;

import dev.nthings.tessera.browser.AnimationEvent;
import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.Events;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.browser.MotionEvent;
import dev.nthings.tessera.browser.TransitionEvent;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.css.Animatable;
import dev.nthings.tessera.css.Animation;
import dev.nthings.tessera.css.CssContent;
import dev.nthings.tessera.css.CssDuration;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Easing;
import dev.nthings.tessera.css.Keyframes;
import dev.nthings.tessera.css.Media;
import dev.nthings.tessera.css.Transform;
import dev.nthings.tessera.css.Transition;
import dev.nthings.tessera.css.Translation;
import java.util.ArrayList;
import java.util.List;

/// A review card with two independent actions. The log shows all motion events that reach the card
/// and stamp, including the ones that do not finish an action.
final class MotionDemo {
  private static final Keyframes PRESS =
      Keyframes.named("stamp")
          .start(s -> s.transform(Transform.scale(1.25)))
          .end(s -> s.transform(Transform.scale(1)));
  private final ElementRef stamp = ElementRef.scoped("stamp");
  private final ElementRef card = ElementRef.scoped("card");
  private final List<String> log = new ArrayList<>();
  private boolean safe;
  private boolean stamping;
  private boolean skipping;
  private boolean review;
  private boolean moving;
  private boolean instant;

  LiveContent view(BrowserRoot root) {
    var entries = Elements.ol().ariaLabel("Motion log");
    log.forEach(entry -> entries.child(Elements.li(entry)));
    return LiveElement.of(Elements.section(Elements.h3("Review card")))
        .children(
            Live.effect(
                "motion",
                services -> {
                  safe = services.matchesMedia(Media.MOTION_SAFE);
                  services.onMediaChange(
                      Media.MOTION_SAFE,
                      allowed -> {
                        safe = allowed;
                        if (!safe) {
                          checkStamp(root);
                          checkMove(root);
                        }
                      });
                }),
            stamp(root),
            Ui.button("Stamp card", () -> startStamp(root)),
            Ui.button("Skip stamp", root.update(() -> skipping = true)),
            card(root),
            Ui.button("Send to review", () -> move(root, true)),
            Ui.button("Return to draft", () -> move(root, false)),
            Ui.checkbox("Instant moves", instant, value -> instant = value))
        .child(entries);
  }

  private void startStamp(BrowserRoot root) {
    if (!stamping) {
      stamping = true;
      skipping = false;
      root.services().afterRender(() -> checkStamp(root));
    }
  }

  private LiveElement stamp(BrowserRoot root) {
    var play = stamping && !skipping;
    var label = Elements.span("Checked").inlineBlock();
    var badge = Elements.div(label).id(stamp).inlineBlock();
    if (play) {
      label.animation(Animation.of(PRESS, CssDuration.ms(300), Easing.easeOut()));
      badge
          .animation(
              Animation.of(Keyframes.FADE_IN, CssDuration.ms(500), Easing.linear()),
              Animation.of(PRESS, CssDuration.ms(1250), Easing.easeOut()))
          .after(s ->
              s.content(CssContent.decorative(" ✓"))
                  .inlineBlock()
                  .animation(Animation.of(PRESS, CssDuration.ms(700), Easing.easeOut())));
    }
    return LiveElement.of(badge)
        .on(Events.ANIMATIONEND, event -> animation(root, event))
        .on(Events.ANIMATIONCANCEL, event -> animation(root, event));
  }

  private void animation(BrowserRoot root, AnimationEvent event) {
    record(root, event, event.animationName());
    if (event.matches(PRESS)) {
      checkStamp(root);
    }
  }

  private void checkStamp(BrowserRoot root) {
    if (stamping && (!safe || !root.services().element(stamp).animating(PRESS))) {
      stamping = false;
      log.add("Stamped");
      root.invalidate();
    }
  }

  private void move(BrowserRoot root, boolean toReview) {
    review = toReview;
    moving = true;
    root.services().afterRender(() -> checkMove(root));
  }

  private LiveElement card(BrowserRoot root) {
    var slide =
        Transition.of(CssDuration.ms(instant ? 0 : 1500), Easing.linear(), Animatable.TRANSLATE)
            .whenMotionSafe();
    var fade = Transition.of(CssDuration.ms(2200), Easing.ease(), Animatable.OPACITY);
    var marker =
        Elements.span(" •")
            .inlineBlock()
            .translate(Translation.x(CssLength.rem(review ? 0.5 : 0)))
            .opacity(review ? 1 : 0.4)
            .transition(slide, fade);
    return LiveElement.of(
            Elements.div(review ? "Review" : "Draft")
                .id(card)
                .translate(Translation.x(CssLength.rem(review ? 2 : 0)))
                .transition(slide)
                .child(marker))
        .on(Events.TRANSITIONEND, event -> transition(root, event))
        .on(Events.TRANSITIONCANCEL, event -> transition(root, event));
  }

  private void transition(BrowserRoot root, TransitionEvent event) {
    record(root, event, event.propertyName());
    if (event.matches(Animatable.TRANSLATE)) {
      checkMove(root);
    }
  }

  // Reversing the move cancels the old transition. Its cancellation must not finish the new one.
  private void checkMove(BrowserRoot root) {
    if (moving && (!safe || !root.services().element(card).transitioning(Animatable.TRANSLATE))) {
      moving = false;
      log.add(review ? "In review" : "In draft");
      root.invalidate();
    }
  }

  private void record(BrowserRoot root, MotionEvent event, String name) {
    var source = event.directTarget() ? "self" : "child";
    log.add(
        event.type()
            + " "
            + name
            + " "
            + source
            + event.pseudoElement()
            + " "
            + Math.round(event.elapsedSeconds() * 1000)
            + "ms");
    root.invalidate();
  }
}
