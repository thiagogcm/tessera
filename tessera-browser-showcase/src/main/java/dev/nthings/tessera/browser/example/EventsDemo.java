package dev.nthings.tessera.browser.example;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveContext;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.browser.event.EventOption;
import dev.nthings.tessera.browser.event.Events;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.core.SvgTag;
import java.util.ArrayList;
import java.util.List;

/// Native event handling: a capture-phase guard on a toolbar, synchronous default prevention,
/// keyboard data that skips input method composition and a one-shot listener, each reported in a
/// visible event log.
final class EventsDemo {
  private final List<String> log = new ArrayList<>();
  private final MotionDemo motion = new MotionDemo();
  private boolean readOnly;
  private boolean armed = true;
  private boolean claimed;
  private final ElementRef plot = ElementRef.scoped("plot");

  private int rewards;

  static BrowserRoot mount(String host) {
    return BrowserRoot.mount(host, new EventsDemo()::view);
  }

  private LiveContent view(LiveContext context) {
    var root = context.root();
    var services = root.services();
    // While it is being offered again the button has no listener; once claimed, the spent
    // listener stays bound until the reward is offered again.
    var reward =
        LiveElement.of(
            Elements.button()
                .onlyIf(!armed, button -> button.boolAttr("disabled"))
                .text(!armed ? "Preparing reward" : claimed ? "Reward claimed" : "Claim reward"));
    if (armed) {
      reward.on(
          Events.CLICK,
          _ -> {
            claimed = true;
            log(root, "reward " + ++rewards);
          },
          EventOption.ONCE);
    }

    var surface =
        Elements.el(SvgTag.SVG)
            .id(plot)
            .attr("viewBox", "0 0 100 50")
            .attr("width", "200")
            .attr("height", "100")
            .ariaLabel("Pointer coordinates")
            .child(
                Elements.el(SvgTag.RECT)
                    .attr("width", "100")
                    .attr("height", "50")
                    .attr("fill", "teal"));
    return LiveElement.of(Elements.section(Elements.h2("Events")).ariaLabel("Events"))
        .child(
            LiveElement.of(Elements.div().ariaLabel("Toolbar"))
                .on(
                    Events.CLICK,
                    event -> {
                      if (readOnly) {
                        event.stopPropagation();
                        log(root, "blocked");
                      }
                    },
                    EventOption.CAPTURE)
                .child(Ui.button("Delete", () -> log(root, "deleted"))))
        .children(
            Ui.checkbox("Read-only", readOnly, value -> readOnly = value),
            LiveElement.of(Elements.label())
                .child(
                    LiveElement.of(Elements.input(InputType.CHECKBOX))
                        .on(
                            Events.CLICK,
                            event -> {
                              event.preventDefault();
                              log(root, "terms must be read first");
                            }))
                .text("Accept terms"),
            // A key that confirms input method text is not a shortcut.
            LiveElement.of(Elements.input(InputType.TEXT).ariaLabel("Shortcut"))
                .on(
                    Events.KEYDOWN,
                    event -> {
                      if (!event.composing()) {
                        log(root, (event.shiftKey() ? "Shift+" : "") + event.key());
                      }
                    }),
            reward,
            Ui.button(
                "Offer another reward",
                () -> {
                  claimed = false;
                  armed = false;
                  // A render without the spent listener arms it again on the next one.
                  services.afterRender(() -> {
                    armed = true;
                    root.invalidate();
                  });
                }))
        .child(
            LiveElement.of(Elements.div("Input surface").attr("class", "input-surface"))
                .on(
                    Events.POINTERDOWN,
                    e ->
                        log(
                            root,
                            e.pointerType()
                                + " "
                                + e.pointerId()
                                + " "
                                + e.buttons()
                                + " "
                                + e.pressure()))
                .on(Events.POINTERCANCEL, e -> log(root, "cancel " + e.pointerId()))
                .on(
                    Events.WHEEL,
                    e -> log(root, e.deltaY() + " " + e.deltaMode()),
                    EventOption.PASSIVE))
        .child(
            LiveElement.of(surface)
                .on(
                    Events.POINTERDOWN,
                    e -> {
                      services.element(plot).capturePointer(e.pointerId());
                      var point = services.element(plot).svgPoint(e.clientX(), e.clientY());
                      point.ifPresent(
                          at -> log(root, Math.round(at.x()) + "," + Math.round(at.y())));
                    })
                .on(
                    Events.POINTERUP,
                    e -> {
                      services.element(plot).releasePointer(e.pointerId());
                      log(root, "released");
                    }))
        .child(Ui.log("Event log", log))
        .child(motion.view(root));
  }

  private void log(BrowserRoot root, String entry) {
    log.add(entry);
    root.invalidate();
  }
}
