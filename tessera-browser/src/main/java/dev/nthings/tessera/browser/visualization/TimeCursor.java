package dev.nthings.tessera.browser.visualization;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.BrowserServices;
import dev.nthings.tessera.browser.Events;
import dev.nthings.tessera.browser.KeyboardEvent;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.browser.LiveComponent;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveContext;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.browser.LiveTree;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.Placer;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Cursor;
import dev.nthings.tessera.css.PositionArea;
import dev.nthings.tessera.css.PositionTry;
import dev.nthings.tessera.visualization.SamplePlot;
import dev.nthings.tessera.visualization.SeriesView;
import dev.nthings.tessera.visualization.TimeSeries;
import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/// A shared time crosshair across SVG plots in one root. Render each guide from [#preview]. Bind
/// each surface with its own stable ref. A keyboard or table position follows focus between plots.
/// Hover previews a sample. Activation commits its time before selecting. The application owns the
/// pin and can retain it after the series rolls over.
public final class TimeCursor {
  private record Position(ElementRef source, long tick) {}

  private record Hover(ElementRef surface, BrowserServices.PreviewFrame frame) {}

  private final @Nullable SeriesView<?> view;
  private OptionalLong position = OptionalLong.empty();
  private @Nullable Position pointer;
  private @Nullable Hover pending;

  public TimeCursor() {
    this(null);
  }

  TimeCursor(@Nullable SeriesView<?> view) {
    this.view = view;
  }

  /// Shared navigation target for keys, assistive technology and adjacent controls. Follow the
  /// latest report until focus or selection, or when that time has left the snapshot.
  public <T> Optional<Sample<T>> position(TimeSeries<T> series) {
    return (position.isPresent() ? series.at(position.orElseThrow()) : Optional.<Sample<T>>empty())
        .or(series::latest);
  }

  /// Never silently move a preview to a different observation when its tick expires.
  public <T> Optional<Sample<T>> preview(TimeSeries<T> series) {
    if (pointer != null) {
      return series.at(pointer.tick());
    }
    return position.isPresent() ? series.at(position.orElseThrow()) : Optional.empty();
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

  // A live window can evict a focused row or the selected report between keystrokes.
  private void navigate(BrowserRoot root, long time) {
    if (view != null && view.following()) {
      view.pause();
    } else if (pointer == null && position.isPresent() && position.orElseThrow() == time) {
      // Holding a key at an endpoint still supersedes a queued hover.
      cancel();
      return;
    }
    seek(time);
    root.invalidate();
  }

  /// Clear on navigation or when replacing the dataset.
  public void clear() {
    cancel();
    pointer = null;
    position = OptionalLong.empty();
  }

  /// Register one native button per time in display order, inside [Live#compose]. Make a new group
  /// when the rows or their actions change. A retained table follows this cursor without rebuilding
  /// its cells. Pause a rolling view before its focused row can disappear.
  public Rows rows(BrowserRoot root) {
    return new Rows(root);
  }

  /// One tab stop at the keyboard position, falling back to the latest displayed observation. Up
  /// and Down follow the order on screen, even for a filtered or newest-first table.
  public final class Rows {
    private final BrowserRoot root;
    private final List<ElementRef> order = new ArrayList<>();
    private final Set<Long> times = new HashSet<>();
    private long latest = Long.MIN_VALUE;

    private Rows(BrowserRoot root) {
      this.root = root;
    }

    /// Place the returned control once. Focus moves the cursor. A native click (including Enter or
    /// Space) commits the timestamp and invokes the action inside a root update.
    public LiveComponent button(long time, TagElement button, Runnable activate) {
      if (!times.add(time)) {
        throw new IllegalArgumentException("Repeated row time " + time);
      }
      latest = Math.max(latest, time);
      int index = order.size();
      var ref = ElementRef.anonymous();
      order.add(ref);
      var host = button.toTagElement().id(ref);
      return new LiveComponent() {
        private @Nullable LiveTree cached;
        private boolean tabStop;

        @Override
        public LiveContent expand(LiveContext context) {
          long at = position.orElse(latest);
          boolean current = time == (times.contains(at) ? at : latest);
          if (cached == null || tabStop != current) {
            tabStop = current;
            cached =
                LiveElement.of(host.tabIndex(current ? 0 : -1))
                    .on(Events.FOCUS, _ -> navigate(root, time))
                    .on(Events.KEYDOWN, event -> move(event, index))
                    .onClick(
                        root.update(() -> {
                          seek(time);
                          activate.run();
                        }))
                    .intoLiveTree();
          }
          return cached;
        }
      };
    }

    private void move(KeyboardEvent event, int index) {
      if (event.composing() || event.ctrlKey() || event.metaKey() || event.altKey()) {
        return;
      }
      int next =
          switch (event.key()) {
            case "ArrowUp" -> Math.max(0, index - 1);
            case "ArrowDown" -> Math.min(order.size() - 1, index + 1);
            case "Home" -> 0;
            case "End" -> order.size() - 1;
            default -> -1;
          };
      if (next >= 0) {
        event.preventDefault();
        if (next != index) {
          root.services().element(order.get(next)).focus();
        }
      }
    }
  }

  /// Inside [Live#compose], share one ordered set of reports across all plots. A trace can omit
  /// undefined values without removing that second from keyboard or pointer navigation.
  public <T> Binding<T> link(
      BrowserRoot root, Placer<LiveContent> at, TimeSeries<T> reports, Consumer<Sample<T>> select) {
    return new Binding<>(root, at, reports, select);
  }

  /// Bindings for this render. Pass [#plot] directly to a chart layout accepting a fresh SVG.
  public final class Binding<T> {
    private final BrowserRoot root;
    private final Placer<LiveContent> at;
    private final TimeSeries<T> reports;
    private final Consumer<Sample<T>> select;
    private @Nullable BiConsumer<TagElement, Sample<T>> tooltip;

    private Binding(
        BrowserRoot root,
        Placer<LiveContent> at,
        TimeSeries<T> reports,
        Consumer<Sample<T>> select) {
      this.root = root;
      this.at = at;
      this.reports = reports;
      this.select = select;
    }

    /// Style and populate the optional browser-positioned hint at the previewed time.
    public Binding<T> tooltip(BiConsumer<TagElement, Sample<T>> content) {
      tooltip = content;
      return this;
    }

    /// The chart owns the fresh SVG. Labels describe the committed navigation target.
    public Function<TagElement, IntoElement> plot(
        ElementRef surface, SamplePlot<?> plot, Function<Sample<T>, String> label) {
      if (!reports.window().equals(plot.window())) {
        throw new IllegalArgumentException("Use the same window for navigation and drawing");
      }
      return svg -> {
        svg.id(surface);
        if (reports.samples().isEmpty()) {
          return svg.role(Role.IMG);
        }
        svg.cursor(Cursor.POINTER);
        var hint = tooltip;
        if (hint == null) {
          return at.place(bind(root, surface, svg, plot, reports, label, select));
        }
        var sample = current(reports).orElseThrow();
        var anchor = plot.timeAnchor(sample.time());
        svg.tooltip(t -> {
          t.anchoredTo(
              anchor.ref(),
              PositionArea.of(PositionArea.Part.BLOCK_START),
              PositionTry.flip(PositionTry.Flip.BLOCK));
          hint.accept(t, sample);
          // A preview must not contradict the value that Enter would select.
          var target = position(reports).orElseThrow();
          if (target.time() != sample.time()) {
            t.ariaLabel(label.apply(target));
          }
        });
        return Elements.fragment(
            anchor, at.place(bind(root, surface, svg, plot, reports, label, select)));
      };
    }
  }

  private <T> LiveElement bind(
      BrowserRoot root,
      ElementRef surface,
      TagElement element,
      SamplePlot<?> plot,
      TimeSeries<T> series,
      Function<Sample<T>, String> label,
      Consumer<Sample<T>> select) {
    var displayed = position(series).orElseThrow();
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
              var hover = pending;
              if (hover == null || hover.surface() != surface) {
                cancel();
                hover = new Hover(surface, services.previewFrame());
                pending = hover;
              }
              hover
                  .frame()
                  .submit(() -> {
                    pending = null;
                    hover(
                        root,
                        surface,
                        services
                            .element(surface)
                            .svgPoint(x, y)
                            .flatMap(p -> plot.pick(p.x(), series)));
                  });
            })
        .on(
            Events.CLICK,
            event -> {
              cancel();
              var picked =
                  event.detail() == 0
                      ? position(series)
                      : services
                          .element(surface)
                          .svgPoint(event.clientX(), event.clientY())
                          .flatMap(p -> plot.pick(p.x(), series));
              if (picked.isEmpty()) {
                leave(root, surface);
                return;
              }
              var sample = picked.orElseThrow();
              root.update(
                      () -> {
                        seek(sample.time());
                        select.accept(sample);
                      })
                  .run();
            })
        .on(
            Events.KEYDOWN,
            event -> {
              if (event.composing() || event.ctrlKey() || event.metaKey() || event.altKey()) {
                return;
              }
              // Input changes the cursor synchronously. Several keys can precede the next render.
              var current = position(series).orElseThrow();
              var samples = series.samples();
              switch (event.key()) {
                case "ArrowLeft", "ArrowDown" ->
                    navigate(root, series.step(current.time(), -1).orElse(current).time());
                case "ArrowRight", "ArrowUp" ->
                    navigate(root, series.step(current.time(), 1).orElse(current).time());
                case "Home" -> navigate(root, samples.getFirst().time());
                case "End" -> navigate(root, samples.getLast().time());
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
              event.preventDefault();
            })
        .on(
            Events.FOCUS,
            _ -> {
              // Freeze the announced time on focus, even before the first key. The feed can
              // keep running while a user reads the value. Hover never supplies this default.
              if (pointer != null && pointer.source() != surface) {
                leave(root, pointer.source());
              }
              cancel();
              var focused = position(series).orElseThrow();
              if (position.isEmpty() || position.orElseThrow() != focused.time()) {
                position = OptionalLong.of(focused.time());
                root.invalidate();
              }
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
    if (pending != null) {
      pending.frame().cancel();
      pending = null;
    }
  }

  private void leave(BrowserRoot root, ElementRef surface) {
    if (pending != null && pending.surface() == surface) {
      cancel();
    }
    if (pointer != null && pointer.source() == surface) {
      pointer = null;
      root.invalidate();
    }
  }
}
