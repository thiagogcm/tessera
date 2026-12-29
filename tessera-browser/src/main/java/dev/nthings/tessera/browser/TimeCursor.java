package dev.nthings.tessera.browser;

import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.visualization.SamplePlot;
import dev.nthings.tessera.visualization.TimeSeries;
import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.function.Consumer;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/// A shared time crosshair across SVG plots in one root. Render each guide from [#preview]. Bind
/// each surface with its own stable ref. A keyboard or table position follows focus between plots.
/// Hover temporarily overrides it. Click or Enter selects. The application owns the pin and can
/// retain it after the series rolls over.
public final class TimeCursor {
  private record Position(ElementRef source, long tick) {}

  private OptionalLong position = OptionalLong.empty();
  private @Nullable Position pointer;
  private @Nullable ElementRef pending;
  private BrowserServices.@Nullable PreviewFrame frame;

  public TimeCursor() {}

  /// Exact keyboard or table position in this snapshot. Use this for a roving tab stop that should
  /// stay put while a pointer explores another chart.
  public <T> Optional<Sample<T>> position(TimeSeries<T> series) {
    return position.isPresent() ? series.at(position.orElseThrow()) : Optional.empty();
  }

  /// Never silently move a preview to a different observation when its tick expires.
  public <T> Optional<Sample<T>> preview(TimeSeries<T> series) {
    return pointer == null ? position(series) : series.at(pointer.tick());
  }

  /// Use this for a readout that follows the newest observation when no preview is available.
  public <T> Optional<Sample<T>> current(TimeSeries<T> series) {
    return preview(series).or(series::latest);
  }

  /// Set the shared keyboard position from another control, for example a row in a table. This
  /// cancels pending hover work. It neither moves DOM focus nor pins the sample. Call inside an
  /// update, just like [#clear]. An unreported tick gives an empty [#preview].
  public void seek(long time) {
    cancel();
    pointer = null;
    position = OptionalLong.of(time);
  }

  /// Clear on navigation or when replacing the dataset.
  public void clear() {
    cancel();
    pointer = null;
    position = OptionalLong.empty();
  }

  // A pointer preview on another plot must not redirect the next keyboard step or activation.
  private <T> Sample<T> keyboard(TimeSeries<T> series) {
    return position(series).or(() -> current(series)).orElseThrow();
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
                      ? Optional.of(keyboard(series))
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
              var current = keyboard(series);
              var samples = series.samples();
              switch (event.key()) {
                case "ArrowLeft", "ArrowDown" ->
                    seek(series.step(current.time(), -1).orElse(current).time());
                case "ArrowRight", "ArrowUp" ->
                    seek(series.step(current.time(), 1).orElse(current).time());
                case "Home" -> seek(samples.getFirst().time());
                case "End" -> seek(samples.getLast().time());
                case "Enter", " " -> {
                  seek(current.time());
                  root.update(() -> select.accept(current)).run();
                  event.preventDefault();
                  return;
                }
                case "Escape" -> {
                  // Let a describing tooltip handle the same Escape.
                  root.update(this::clear).run();
                  return;
                }
                default -> {
                  return;
                }
              }
              root.invalidate();
              event.preventDefault();
            })
        .on(
            Events.FOCUS,
            _ -> {
              // Tab restores the shared position even if the mouse is still over a sibling.
              if (pointer != null && pointer.source() != surface) {
                leave(root, pointer.source());
              }
              cancel();
            })
        .on(Events.POINTERLEAVE, _ -> leave(root, surface))
        .on(Events.POINTERCANCEL, _ -> leave(root, surface))
        .child(
            Live.effect("time-cursor", lifetime -> lifetime.onDispose(() -> leave(root, surface))));
  }

  private void hover(BrowserRoot root, ElementRef surface, Optional<? extends Sample<?>> at) {
    if (at.isEmpty()) {
      leave(root, surface);
      return;
    }
    long time = at.orElseThrow().time();
    if (pointer == null || pointer.source() != surface || pointer.tick() != time) {
      pointer = new Position(surface, time);
      root.invalidate();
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
    if (pointer != null && pointer.source() == surface) {
      pointer = null;
      root.invalidate();
    }
  }
}
