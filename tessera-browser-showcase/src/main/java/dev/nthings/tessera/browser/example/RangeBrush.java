package dev.nthings.tessera.browser.example;

import static dev.nthings.tessera.browser.example.Checkout.FULL;
import static dev.nthings.tessera.css.CssColor.srgb;
import static dev.nthings.tessera.css.CssLength.pct;
import static dev.nthings.tessera.css.CssLength.px;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.BrowserServices;
import dev.nthings.tessera.browser.Events;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.browser.PointerEvent;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssNumber;
import dev.nthings.tessera.css.Cursor;
import dev.nthings.tessera.css.CustomProperty;
import dev.nthings.tessera.css.Media;
import dev.nthings.tessera.css.TouchAction;
import dev.nthings.tessera.visualization.TimeWindow;
import java.util.function.Consumer;
import java.util.function.LongConsumer;
import org.jspecify.annotations.Nullable;

/// The overview always spans the full request. Only the detail rows zoom.
final class RangeBrush {
  private static final CustomProperty LEFT = CustomProperty.named("brush-start");
  private static final CustomProperty WIDTH = CustomProperty.named("brush-width");
  private final ElementRef ruler = ElementRef.scoped("overview");
  private final Consumer<TimeWindow> commit;

  private record Drag(int pointer, long start, BrowserServices.PreviewFrame preview) {}

  private @Nullable Drag drag;

  RangeBrush(Consumer<TimeWindow> commit) {
    this.commit = commit;
  }

  LiveContent view(BrowserRoot root, TimeWindow window) {
    var services = root.services();
    var left = FULL.fraction(window.start());
    var length = FULL.fraction(window.end()) - left;
    var range =
        Elements.div()
            .id(ruler)
            .role(Role.GROUP)
            .ariaLabel("Trace overview")
            .tabIndex(0)
            .touchAction(TouchAction.PAN_Y_PINCH_ZOOM)
            .cursor(Cursor.GRAB)
            .bg(srgb(0x2b425a))
            .rounded(px(6))
            .py(px(10))
            .styles(
                s -> s.customProperty(LEFT, CssNumber.of(0)).customProperty(WIDTH, CssNumber.of(0)))
            .child(
                Elements.div()
                    .blockSize(px(10))
                    .rounded(px(3))
                    .bg(Checkout.Service.CHECKOUT.color)
                    .on(
                        Media.FORCED_COLORS,
                        s ->
                            s.borderBlockStart(
                                Border.solid(px(4), Checkout.Service.CHECKOUT.color)))
                    .live(s -> s.ms(pct(100 * left)).inlineSize(pct(100 * length))))
            .child(
                Elements.div()
                    .blockSize(px(10))
                    .bg(Checkout.Service.STOCK.color)
                    .on(
                        Media.FORCED_COLORS,
                        s -> s.borderBlockStart(Border.solid(px(4), Checkout.Service.STOCK.color)))
                    .ms(pct(100).times(CssNumber.property(LEFT)))
                    .inlineSize(pct(100).times(CssNumber.property(WIDTH))));
    var surface =
        LiveElement.of(range)
            .on(Events.POINTERDOWN, e -> begin(services, e))
            .on(Events.POINTERMOVE, e -> move(services, e))
            .on(
                Events.BLUR,
                _ -> {
                  if (drag != null) {
                    cancel(services, drag.pointer());
                  }
                })
            .on(Events.POINTERUP, e -> finish(root, e))
            .on(Events.POINTERCANCEL, e -> cancel(services, e.pointerId()))
            .on(Events.LOSTPOINTERCAPTURE, e -> cancel(services, e.pointerId()))
            .on(
                Events.KEYDOWN,
                e -> {
                  if (e.key().equals("Escape") && drag != null) {
                    cancel(services, drag.pointer());
                  }
                });
    return LiveElement.of(Elements.div().my(px(12)))
        .child(Elements.strong("Showing " + window.start() + "–" + window.end() + " ms"))
        .child(
            Elements.small("Drag across 0–160 ms or adjust the endpoints. Escape cancels a drag.")
                .block()
                .my(px(6)))
        .child(surface)
        .child(
            LiveElement.of(Elements.div().flex().flexWrap().gap(px(12)).my(px(8)))
                .child(
                    endpoint(
                        "Start",
                        FULL.start(),
                        window.end() - 1,
                        window.start(),
                        value -> commit.accept(new TimeWindow(value, window.end()))))
                .child(
                    endpoint(
                        "End",
                        window.start() + 1,
                        FULL.end(),
                        window.end(),
                        value -> commit.accept(new TimeWindow(window.start(), value)))));
  }

  private static LiveElement endpoint(
      String name, long min, long max, long current, LongConsumer changed) {
    return LiveElement.of(Elements.label(name + " (ms) "))
        .child(
            LiveElement.of(
                    Elements.input(InputType.RANGE)
                        .accentColor(Checkout.Service.CHECKOUT.color)
                        .attr("min", Long.toString(min))
                        .attr("max", Long.toString(max)))
                .bindValue(Long.toString(current))
                .onValueChange(value -> changed.accept(Long.parseLong(value))));
  }

  private long sample(BrowserServices services, double x) {
    var box = services.bounds(ruler);
    return box.width() > 0 ? FULL.timeAt((x - box.left()) / box.width()) : -1;
  }

  private void begin(BrowserServices services, PointerEvent event) {
    if (drag != null || !event.isPrimary() || event.button() != 0) {
      return;
    }
    var start = sample(services, event.clientX());
    if (start < 0) {
      return;
    }
    services.focus(ruler);
    services.capturePointer(ruler, event.pointerId());
    drag = new Drag(event.pointerId(), start, services.previewFrame());
  }

  private void move(BrowserServices services, PointerEvent event) {
    var active = drag;
    if (active == null || active.pointer() != event.pointerId()) {
      return;
    }
    var x = event.clientX();
    active
        .preview()
        .submit(() -> {
          var end = sample(services, x);
          if (end >= 0) {
            services.previewNumber(ruler, LEFT, FULL.fraction(Math.min(active.start(), end)));
            services.previewNumber(
                ruler, WIDTH, Math.abs(FULL.fraction(active.start()) - FULL.fraction(end)));
          }
        });
  }

  private void finish(BrowserRoot root, PointerEvent event) {
    var active = drag;
    if (active == null || active.pointer() != event.pointerId()) {
      return;
    }
    var end = sample(root.services(), event.clientX());
    cancel(root.services(), event.pointerId());
    if (end >= 0 && end != active.start()) {
      var next = new TimeWindow(Math.min(active.start(), end), Math.max(active.start(), end));
      root.update(() -> commit.accept(next)).run();
    }
  }

  private void cancel(BrowserServices services, int pointer) {
    var active = drag;
    if (active == null || active.pointer() != pointer) {
      return;
    }
    drag = null;
    active.preview().cancel();
    services.clearPreview(ruler, LEFT);
    services.clearPreview(ruler, WIDTH);
    services.releasePointer(ruler, pointer);
  }
}
