package dev.nthings.tessera.browser;

import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.visualization.SamplePlot;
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
  private record Position(ElementRef source, long tick) {}

  private @Nullable Position keyboard;
  private @Nullable Position pointer;
  private boolean keyboardLast;
  private @Nullable ElementRef pending;
  private BrowserServices.@Nullable PreviewFrame frame;

  public TimeCursor() {}

  /// Never silently move a preview to a different observation when its tick expires.
  public <T> Optional<Sample<T>> preview(TimeSeries<T> series) {
    var active = active();
    return active == null ? Optional.empty() : series.at(active.tick());
  }

  /// Use this for a readout that follows the newest observation when no preview is available.
  public <T> Optional<Sample<T>> current(TimeSeries<T> series) {
    return preview(series).or(series::latest);
  }

  private @Nullable Position active() {
    return keyboard != null && (keyboardLast || pointer == null) ? keyboard : pointer;
  }

  /// Clear on navigation or when replacing the dataset.
  public void clear() {
    cancel();
    keyboard = pointer = null;
  }

  /// Bind a labelled SVG, with an accessible value for each observation. Crossing several samples
  /// in one frame previews only the last. Moving within one sample requests no render.
  public <T> LiveElement bind(
      BrowserRoot root,
      ElementRef surface,
      TagElement svg,
      SamplePlot<T> plot,
      Function<Sample<T>, String> label,
      Consumer<Sample<T>> select) {
    var series = plot.series();
    var element = svg.copy().id(surface);
    if (series.samples().isEmpty()) {
      return LiveElement.of(element.role(Role.IMG));
    }
    var displayed = current(series).orElseThrow();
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
                hover(
                    root, surface, services.svgPoint(surface, x, y).flatMap(p -> plot.pick(p.x())));
              });
            })
        .on(
            Events.CLICK,
            event -> {
              cancel();
              var picked =
                  event.detail() == 0
                      ? current(series)
                      : services
                          .svgPoint(surface, event.clientX(), event.clientY())
                          .flatMap(p -> plot.pick(p.x()));
              // A click can cancel the last queued move. Resolve the hover now, including a gap.
              if (event.detail() != 0 && !event.pointerType().equals("touch")) {
                hover(root, surface, picked);
              }
              picked.ifPresent(sample -> root.update(() -> select.accept(sample)).run());
            })
        .on(
            Events.KEYDOWN,
            event -> {
              if (event.composing() || event.ctrlKey() || event.metaKey() || event.altKey()) {
                return;
              }
              // Input changes the cursor synchronously. Several keys can precede the next render.
              var current = current(series).orElseThrow();
              var samples = series.samples();
              switch (event.key()) {
                case "ArrowLeft", "ArrowDown" ->
                    show(
                        root,
                        surface,
                        series.step(current.time(), -1).orElse(current).time(),
                        true);
                case "ArrowRight", "ArrowUp" ->
                    show(
                        root, surface, series.step(current.time(), 1).orElse(current).time(), true);
                case "Home" -> show(root, surface, samples.getFirst().time(), true);
                case "End" -> show(root, surface, samples.getLast().time(), true);
                case "Enter", " " -> root.update(() -> select.accept(current)).run();
                case "Escape" -> root.update(this::clear).run();
                default -> {
                  return;
                }
              }
              cancel();
              event.preventDefault();
            })
        .on(Events.POINTERLEAVE, _ -> leave(root, surface, false))
        .on(Events.POINTERCANCEL, _ -> leave(root, surface, false))
        .on(Events.BLUR, _ -> leave(root, surface, true))
        .child(
            Live.effect(
                "time-cursor",
                lifetime ->
                    lifetime.onDispose(() -> {
                      leave(root, surface, false);
                      leave(root, surface, true);
                    })));
  }

  private void hover(BrowserRoot root, ElementRef surface, Optional<? extends Sample<?>> at) {
    at.ifPresentOrElse(
        sample -> show(root, surface, sample.time(), false), () -> leave(root, surface, false));
  }

  private void show(BrowserRoot root, ElementRef surface, long time, boolean fromKeyboard) {
    var previous = active();
    var at = new Position(surface, time);
    if (fromKeyboard) {
      keyboard = at;
    } else {
      pointer = at;
    }
    keyboardLast = fromKeyboard;
    if (previous == null || previous.tick() != time) {
      root.invalidate();
    }
  }

  private void cancel() {
    if (pending != null && frame != null) {
      frame.cancel();
      pending = null;
    }
  }

  private void leave(BrowserRoot root, ElementRef surface, boolean fromKeyboard) {
    var previous = active();
    if (fromKeyboard) {
      if (keyboard != null && keyboard.source() == surface) {
        keyboard = null;
      }
    } else {
      if (pending == surface) {
        cancel();
      }
      if (pointer != null && pointer.source() == surface) {
        pointer = null;
      }
    }
    if (previous != active()) {
      root.invalidate();
    }
  }
}
