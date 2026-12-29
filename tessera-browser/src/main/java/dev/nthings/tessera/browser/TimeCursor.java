package dev.nthings.tessera.browser;

import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.visualization.SeriesPlot;
import dev.nthings.tessera.visualization.TimeSeries;
import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/// A shared time crosshair across SVG plots in one root. Render each guide from [#preview]. Bind
/// each surface with its own stable ref. Hover and arrows preview, click or Enter selects. The
/// application owns the pinned sample and can retain it after the series rolls over.
public final class TimeCursor {
  private @Nullable ElementRef owner;
  private long tick;
  private @Nullable ElementRef pending;
  private BrowserServices.@Nullable PreviewFrame frame;

  public TimeCursor() {}

  /// Never silently move a preview to a different observation when its tick expires.
  public <T> Optional<Sample<T>> preview(TimeSeries<T> series) {
    return owner == null ? Optional.empty() : series.nearest(tick).filter(s -> s.time() == tick);
  }

  private <T> Sample<T> current(TimeSeries<T> series) {
    return preview(series).orElse(series.samples().getLast());
  }

  /// Clear on navigation or when replacing the dataset.
  public void clear() {
    cancel();
    owner = null;
  }

  /// Bind a labelled SVG, with an accessible value for each observation. Crossing several samples
  /// in one frame previews only the last. Moving within one sample requests no render.
  public <T> LiveElement bind(
      BrowserRoot root,
      ElementRef surface,
      TagElement svg,
      SeriesPlot<T> plot,
      Function<Sample<T>, String> label,
      Consumer<Sample<T>> select) {
    var series = plot.series();
    var element = svg.copy().id(surface);
    if (series.samples().isEmpty()) {
      return LiveElement.of(element.role(Role.IMG));
    }
    var displayed = current(series);
    var window = series.window();
    element
        .role(Role.SLIDER)
        .tabIndex(0)
        .ariaValueMin(0)
        .ariaValueMax(window.duration())
        .ariaValueNow(displayed.time() - window.start())
        .ariaValueText(label.apply(displayed));
    var services = root.services();
    return LiveElement.of(element)
        .on(
            Events.POINTERMOVE,
            event -> {
              if (!event.isPrimary() || event.pointerType().equals("touch")) {
                return;
              }
              double x = event.clientX();
              double y = event.clientY();
              if (frame == null) {
                frame = services.previewFrame();
              }
              pending = surface;
              frame.submit(() -> {
                pending = null;
                services
                    .svgPoint(surface, x, y)
                    .flatMap(p -> plot.pick(p.x()))
                    .ifPresent(sample -> show(root, surface, sample.time()));
              });
            })
        .on(
            Events.CLICK,
            event -> {
              cancel();
              var picked =
                  event.detail() == 0
                      ? Optional.of(current(series))
                      : services
                          .svgPoint(surface, event.clientX(), event.clientY())
                          .flatMap(p -> plot.pick(p.x()));
              picked.ifPresent(sample -> root.update(() -> select.accept(sample)).run());
            })
        .on(
            Events.KEYDOWN,
            event -> {
              if (event.composing() || event.ctrlKey() || event.metaKey() || event.altKey()) {
                return;
              }
              // Input changes the cursor synchronously. Several keys can precede the next render.
              var current = current(series);
              var samples = series.samples();
              switch (event.key()) {
                case "ArrowLeft", "ArrowDown" ->
                    show(root, surface, series.step(current.time(), -1).orElse(current).time());
                case "ArrowRight", "ArrowUp" ->
                    show(root, surface, series.step(current.time(), 1).orElse(current).time());
                case "Home" -> show(root, surface, samples.getFirst().time());
                case "End" -> show(root, surface, samples.getLast().time());
                case "Enter", " " -> root.update(() -> select.accept(current)).run();
                case "Escape" -> leave(root, surface);
                default -> {
                  return;
                }
              }
              cancel();
              event.preventDefault();
            })
        .on(Events.POINTERLEAVE, _ -> leave(root, surface))
        .on(Events.POINTERCANCEL, _ -> leave(root, surface))
        .on(Events.BLUR, _ -> leave(root, surface))
        .child(
            Live.effect(
                "time-cursor",
                lifetime ->
                    lifetime.onDispose(() -> {
                      if (pending == surface) {
                        cancel();
                      }
                      if (owner == surface) {
                        owner = null;
                      }
                    })));
  }

  private void show(BrowserRoot root, ElementRef surface, long time) {
    if (owner != surface || tick != time) {
      root.update(
              () -> {
                owner = surface;
                tick = time;
              })
          .run();
    }
  }

  private void cancel() {
    if (pending != null && frame != null) {
      frame.cancel();
      pending = null;
    }
  }

  private void leave(BrowserRoot root, ElementRef surface) {
    if (pending == surface) {
      cancel();
    }
    if (owner == surface) {
      root.update(() -> owner = null).run();
    }
  }
}
