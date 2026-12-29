package dev.nthings.tessera.browser.example;

import static dev.nthings.tessera.browser.example.Checkout.FULL;
import static dev.nthings.tessera.css.CssColor.srgb;
import static dev.nthings.tessera.css.CssLength.pct;
import static dev.nthings.tessera.css.CssLength.px;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.browser.TimeBrush;
import dev.nthings.tessera.browser.TimeSlider;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssNumber;
import dev.nthings.tessera.css.Cursor;
import dev.nthings.tessera.css.Media;
import dev.nthings.tessera.css.TouchAction;
import dev.nthings.tessera.visualization.TimeViewport;
import java.util.function.Consumer;

/// The overview always spans the full request. Only the detail rows zoom.
final class RangeBrush {
  private final ElementRef ruler = ElementRef.scoped("overview");
  private final TimeBrush brush = TimeBrush.html(ruler);
  private final Consumer<TimeViewport> commit;

  RangeBrush(Consumer<TimeViewport> commit) {
    this.commit = commit;
  }

  LiveContent view(BrowserRoot root, TimeViewport viewport) {
    var window = viewport.window();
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
            .styles(TimeBrush.PREVIEW)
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
                    .ms(pct(100).times(CssNumber.property(TimeBrush.START)))
                    .inlineSize(pct(100).times(CssNumber.property(TimeBrush.WIDTH))));
    var surface = brush.bind(root, LiveElement.of(range), viewport, commit);
    return LiveElement.of(Elements.div().my(px(12)))
        .child(Elements.strong("Showing " + window.start() + "–" + window.end() + " ms"))
        .child(
            Elements.small(
                    "Drag to zoom or use + and −. Arrows pan. Home resets. Escape cancels a drag.")
                .block()
                .my(px(6)))
        .child(surface)
        .child(
            LiveElement.of(Elements.div().flex().flexWrap().gap(px(12)).my(px(8)))
                .child(endpoint("Start", TimeSlider.START, viewport))
                .child(endpoint("End", TimeSlider.END, viewport)));
  }

  private LiveElement endpoint(String name, TimeSlider end, TimeViewport viewport) {
    return LiveElement.of(Elements.label(name + " (ms) "))
        .child(
            end.bind(
                Elements.input(InputType.RANGE).accentColor(Checkout.Service.CHECKOUT.color),
                viewport,
                n -> n + " ms",
                commit));
  }
}
