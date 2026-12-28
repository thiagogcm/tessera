package dev.nthings.tessera.browser;

import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.CssNumber;
import dev.nthings.tessera.css.CustomProperty;
import dev.nthings.tessera.css.StyleBlock;
import dev.nthings.tessera.visualization.TimeViewport;
import dev.nthings.tessera.visualization.TimeWindow;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/// Horizontal range selection on a full-domain overview. Keep one instance per stable host and key
/// the host when replacing the brush or dataset. The host must be focusable. Use
/// `TouchAction.PAN_Y_PINCH_ZOOM` to preserve page scrolling and browser zoom. Apply [#PREVIEW] to
/// the preview target. Its descendants can read [#START] and [#WIDTH].
public final class TimeBrush {
  public static final CustomProperty START = CustomProperty.named("brush-start");
  public static final CustomProperty WIDTH = CustomProperty.named("brush-width");
  public static final StyleBlock PREVIEW =
      s -> s.customProperty(START, CssNumber.of(0)).customProperty(WIDTH, CssNumber.of(0));
  private static final int TAP_SLOP = 4;

  private final ElementRef surface;
  private final ElementRef preview;
  private final double svgWidth;
  private final BiConsumer<BrowserServices, SvgPoint> pick;
  private @Nullable Drag drag;

  private record Drag(
      int id,
      double x,
      double y,
      long start,
      TimeWindow domain,
      BrowserServices.PreviewFrame frame,
      Runnable cleanup) {}

  private TimeBrush(
      ElementRef surface,
      ElementRef preview,
      double svgWidth,
      BiConsumer<BrowserServices, SvgPoint> pick) {
    this.surface = surface;
    this.preview = preview;
    this.svgWidth = svgWidth;
    this.pick = pick;
  }

  /// The surface's bounding rectangle spans the domain and receives the preview properties.
  public static TimeBrush html(ElementRef surface) {
    return new TimeBrush(surface, surface, 0, (_, _) -> {});
  }

  /// The surface spans x = 0 through `width` in local SVG units. The preview may be a sibling HTML
  /// overlay. A tap delivers the unmodified local point for
  /// [dev.nthings.tessera.visualization.IntervalPlot#pick].
  public static TimeBrush svg(
      ElementRef surface,
      double width,
      ElementRef preview,
      BiConsumer<BrowserServices, SvgPoint> pick) {
    if (!(width > 0 && Double.isFinite(width))) {
      throw new IllegalArgumentException("Expected a positive finite SVG width");
    }
    return new TimeBrush(surface, preview, width, pick);
  }

  /// Place this band over the SVG inside a positioned wrapper and give it a background. It follows
  /// the pointer without invalidating the root and never intercepts events.
  public TagElement overlay() {
    if (svgWidth == 0) {
      throw new IllegalStateException("HTML brushes preview directly on the host");
    }
    return Elements.div()
        .id(preview)
        .ariaHidden(true)
        .absolute()
        .pointerEventsNone()
        .styles(PREVIEW)
        .insetBlockStart(CssLength.zero())
        .insetBlockEnd(CssLength.zero())
        .insetInlineStart(CssLength.pct(100).times(CssNumber.property(START)))
        .inlineSize(CssLength.pct(100).times(CssNumber.property(WIDTH)));
  }

  /// Installs pointer capture, cancellation and navigation. Changes and taps invalidate the root. A
  /// move only updates the CSS preview. Arrow keys pan, +/- zoom, Home resets. Alt+wheel zooms
  /// toward the cursor. Other wheel events and pinch gestures retain their browser defaults.
  public LiveElement bind(
      BrowserRoot root, LiveElement host, TimeViewport view, Consumer<TimeViewport> change) {
    var services = root.services();
    return host.on(Events.POINTERDOWN, e -> begin(root, e, view.domain()))
        .on(Events.POINTERMOVE, e -> move(services, e))
        .on(Events.POINTERUP, e -> finish(root, e, view, change))
        .on(Events.POINTERCANCEL, e -> cancel(e.pointerId()))
        .on(Events.LOSTPOINTERCAPTURE, e -> cancel(e.pointerId()))
        .on(Events.BLUR, _ -> cancel())
        .on(Events.KEYDOWN, e -> key(root, e, view, change))
        .on(Events.WHEEL, e -> wheel(root, e, view, change))
        .child(Live.effect("time-brush", owner -> owner.onDispose(this::cancel)));
  }

  private void begin(BrowserRoot root, PointerEvent e, TimeWindow domain) {
    if (drag != null || !e.isPrimary() || e.button() != 0) {
      return;
    }
    var services = root.services();
    var at = point(services, e.clientX(), e.clientY());
    if (at.isEmpty()) {
      return;
    }
    // Retire the exact nodes that received capture and styles, even after a keyed replacement.
    var target = root.resolve(surface);
    var overlay = root.resolve(preview);
    int id = e.pointerId();
    services.focus(surface);
    services.capturePointer(surface, id);
    drag =
        new Drag(
            id,
            e.clientX(),
            e.clientY(),
            time(domain, at.orElseThrow()),
            domain,
            services.previewFrame(),
            () -> {
              Dom.removeStyleProperty(overlay, START.toCss());
              Dom.removeStyleProperty(overlay, WIDTH.toCss());
              Dom.releasePointer(target, id);
            });
  }

  private void move(BrowserServices services, PointerEvent e) {
    var active = drag;
    if (active == null || active.id() != e.pointerId()) {
      return;
    }
    double x = e.clientX();
    double y = e.clientY();
    active
        .frame()
        .submit(() ->
            point(services, x, y)
                .ifPresent(p -> {
                  var domain = active.domain();
                  double start = domain.fraction(active.start());
                  double end = domain.fraction(time(domain, p));
                  services.previewNumber(preview, START, Math.min(start, end));
                  services.previewNumber(preview, WIDTH, Math.abs(end - start));
                }));
  }

  private void finish(
      BrowserRoot root, PointerEvent e, TimeViewport view, Consumer<TimeViewport> change) {
    var active = drag;
    if (active == null || active.id() != e.pointerId()) {
      return;
    }
    var at = point(root.services(), e.clientX(), e.clientY());
    cancel();
    if (at.isEmpty() || !active.domain().equals(view.domain())) {
      return;
    }
    var p = at.orElseThrow();
    if (Math.abs(e.clientX() - active.x()) < TAP_SLOP) {
      if (svgWidth > 0 && Math.abs(e.clientY() - active.y()) < TAP_SLOP) {
        root.update(() -> pick.accept(root.services(), p)).run();
      }
      return;
    }
    var next = view.brush(active.start(), time(view.domain(), p));
    if (!next.equals(view)) {
      root.update(() -> change.accept(next)).run();
    }
  }

  private Optional<SvgPoint> point(BrowserServices services, double x, double y) {
    if (svgWidth > 0) {
      return services.svgPoint(surface, x, y);
    }
    var box = services.bounds(surface);
    return box.width() > 0
        ? Optional.of(new SvgPoint((x - box.left()) / box.width(), 0))
        : Optional.empty();
  }

  private long time(TimeWindow domain, SvgPoint point) {
    return domain.timeAt(svgWidth > 0 ? point.x() / svgWidth : point.x());
  }

  private void cancel(int id) {
    if (drag != null && drag.id() == id) {
      cancel();
    }
  }

  private void cancel() {
    var active = drag;
    if (active != null) {
      drag = null;
      active.frame().cancel();
      active.cleanup().run();
    }
  }

  private void key(
      BrowserRoot root, KeyboardEvent e, TimeViewport view, Consumer<TimeViewport> change) {
    if (e.composing() || e.ctrlKey() || e.metaKey() || e.altKey()) {
      return;
    }
    if (drag != null) {
      if (e.key().equals("Escape")) {
        cancel();
      }
      return;
    }
    long step = Math.max(1, view.window().duration() / 10);
    var next =
        switch (e.key()) {
          case "ArrowLeft" -> view.pan(-step);
          case "ArrowRight" -> view.pan(step);
          case "+", "=" -> view.zoom(2, .5);
          case "-" -> view.zoom(.5, .5);
          case "Home" -> view.reset();
          default -> null;
        };
    if (next != null) {
      e.preventDefault();
      root.update(() -> change.accept(next)).run();
    }
  }

  private void wheel(
      BrowserRoot root, WheelEvent e, TimeViewport view, Consumer<TimeViewport> change) {
    if (drag != null || !e.altKey() || e.ctrlKey() || e.metaKey() || e.deltaY() == 0) {
      return;
    }
    var at = point(root.services(), e.clientX(), e.clientY());
    if (at.isEmpty()) {
      return;
    }
    e.preventDefault();
    var anchor = view.window().fraction(time(view.domain(), at.orElseThrow()));
    var delta =
        e.deltaY()
            * switch (e.deltaMode()) {
              case PIXEL -> .002;
              case LINE -> .04;
              case PAGE -> .5;
            };
    var next = view.zoom(Math.pow(2, -Math.clamp(delta, -1, 1)), anchor);
    if (!next.equals(view)) {
      root.update(() -> change.accept(next)).run();
    }
  }
}
