package dev.nthings.tessera.browser.example;

import static dev.nthings.tessera.css.CssLength.pct;
import static dev.nthings.tessera.css.CssLength.px;

import dev.nthings.tessera.browser.BrowserServices;
import dev.nthings.tessera.browser.Cancellable;
import dev.nthings.tessera.browser.Effect;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.browser.LiveComponent;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveContext;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.browser.event.Events;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.css.CssNumber;
import dev.nthings.tessera.css.CustomProperty;
import dev.nthings.tessera.css.Tokens;
import java.time.Duration;

/// Drag for feedback on each frame. Releasing the slider commits the width once.
final class WidthDemo implements LiveComponent {
  private static final CustomProperty WIDTH = CustomProperty.named("bar-width");
  private final ElementRef bar = ElementRef.scoped("width-preview");
  private final Effect.Resource<BrowserServices.PreviewFrame> preview =
      Effect.resource(BrowserServices::previewFrame);
  private Cancellable reset = () -> {};
  private boolean highlighted;
  private int width = 50;

  @Override
  public LiveContent expand(LiveContext context) {
    var root = context.root();
    var services = root.services();
    var slider =
        LiveElement.of(Elements.input(InputType.RANGE).ariaLabel("Bar width").initialValue("50"))
            .onValueChange(value -> {
              var sample = Integer.parseInt(value);
              preview.get().submit(() -> services.element(bar).previewNumber(WIDTH, sample));
            })
            .on(
                Events.CHANGE,
                event -> {
                  preview.get().cancel();
                  width = Integer.parseInt(event.control().value());
                  services.afterRender(() -> services.element(bar).clearPreview(WIDTH));
                });
    return LiveElement.of(Elements.section().maxInlineSize(px(300)).child(Elements.h2("Bar width")))
        .child(Live.effect("preview", preview))
        .child(slider)
        .child(
            Elements.div()
                .id(bar)
                .styles(style -> style.customProperty(WIDTH, CssNumber.of(width)))
                .inlineSize(pct(1).times(CssNumber.property(WIDTH)))
                .blockSize(px(12))
                .bg(highlighted ? Tokens.ACCENT_PRIMARY : Tokens.TEXT_MUTED))
        .child(Elements.p("Width " + width + "%"))
        .child(
            Ui.button(
                highlighted ? "Highlighted" : "Highlight bar",
                root.update(() -> {
                  highlighted = true;
                  reset.cancel();
                  reset = services.timeout(Duration.ofSeconds(2), () -> highlighted = false);
                })));
  }
}
