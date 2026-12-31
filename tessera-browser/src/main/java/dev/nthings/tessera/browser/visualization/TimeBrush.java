package dev.nthings.tessera.browser.visualization;

import dev.nthings.tessera.browser.BrowserElement;
import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.BrowserServices;
import dev.nthings.tessera.browser.Events;
import dev.nthings.tessera.browser.KeyboardEvent;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.browser.PointerEvent;
import dev.nthings.tessera.browser.SvgPoint;
import dev.nthings.tessera.browser.WheelEvent;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.CssNumber;
import dev.nthings.tessera.css.Cursor;
import dev.nthings.tessera.css.CustomProperty;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.StyleBlock;
import dev.nthings.tessera.css.TouchAction;
import dev.nthings.tessera.visualization.Interval;
import dev.nthings.tessera.visualization.IntervalPlot;
import dev.nthings.tessera.visualization.SeriesChart;
import dev.nthings.tessera.visualization.SeriesView;
import dev.nthings.tessera.visualization.TimeNavigation;
import dev.nthings.tessera.visualization.TimeViewport;
import dev.nthings.tessera.visualization.TimeWindow;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.LongFunction;
import org.jspecify.annotations.Nullable;

/// Horizontal range selection on a full-domain overview. Keep one instance per stable host and key
/// the host when replacing the brush or dataset. The binding owns focusability, pointer capture and
/// touch policy. Label the surface and provide equivalent controls for tap actions.
public final class TimeBrush {
  public static final CustomProperty START = CustomProperty.named("brush-start");
  public static final CustomProperty WIDTH = CustomProperty.named("brush-width");
  private static final StyleBlock PREVIEW =
      s -> s.customProperty(START, CssNumber.of(0)).customProperty(WIDTH, CssNumber.of(0));
  private static final int TAP_SLOP = 4;

  private final ElementRef surface = ElementRef.anonymous();
  private final ElementRef preview;
  private final double svgWidth;
  private final BiConsumer<BrowserServices, SvgPoint> pick;
  private final WheelZoom zoom = new WheelZoom();
  private @Nullable Drag drag;

  private record Drag(
      int id,
      double x,
      double y,
      long start,
      TimeViewport view,
      BrowserServices.PreviewFrame frame,
      BrowserElement.Held target,
      BrowserElement.@Nullable Held overlay) {

    void release() {
      frame.cancel();
      if (overlay != null) {
        overlay.clearPreview(START);
        overlay.clearPreview(WIDTH);
      }
      target.releasePointer(id);
    }
  }

  private TimeBrush(double svgWidth, BiConsumer<BrowserServices, SvgPoint> pick) {
    preview = svgWidth == 0 ? surface : ElementRef.anonymous();
    this.svgWidth = svgWidth;
    this.pick = pick;
  }

  /// Keep the overview's domain fixed while the pointer owns a drag. A live display can defer
  /// advancing its rolling window until release or cancellation, while recording continues.
  public boolean dragging() {
    return drag != null;
  }

  /// The surface's bounding rectangle spans the domain and receives the preview properties.
  public static TimeBrush html() {
    return new TimeBrush(0, (_, _) -> {});
  }

  /// Tap a visible bar using the same projection as the overview.
  public static <T> TimeBrush svg(
      IntervalPlot<T> plot, BiConsumer<BrowserServices, Interval<T>> pick) {
    return svg(
        plot.width(),
        (services, point) ->
            plot.pick(point.x(), point.y()).ifPresent(row -> pick.accept(services, row)));
  }

  /// The surface spans x = 0 through `width` in local SVG units. The preview may be a sibling HTML
  /// overlay. A tap delivers the unmodified local point for
  /// [dev.nthings.tessera.visualization.IntervalPlot#pick].
  public static TimeBrush svg(double width, BiConsumer<BrowserServices, SvgPoint> pick) {
    if (!(width > 0 && Double.isFinite(width))) {
      throw new IllegalArgumentException("Expected a positive finite SVG width");
    }
    return new TimeBrush(width, pick);
  }

  /// Place this optional band over the SVG in a positioned wrapper with a background. It follows
  /// the pointer without invalidating the root and never intercepts events.
  public TagElement overlay() {
    if (svgWidth == 0) {
      throw new IllegalStateException("HTML brushes preview directly on the host");
    }
    return Elements.div()
        .id(preview)
        .attr("dir", "ltr")
        .ariaHidden(true)
        .absolute()
        .pointerEventsNone()
        .styles(PREVIEW)
        .insetBlockStart(CssLength.zero())
        .insetBlockEnd(CssLength.zero())
        .insetInlineStart(CssLength.pct(100).times(CssNumber.property(START)))
        .inlineSize(CssLength.pct(100).times(CssNumber.property(WIDTH)));
  }

  /// Show the full series with the current interval outlined and a translucent drag preview. Keep
  /// the chart prepared from [dev.nthings.tessera.visualization.SeriesView#overview], and render
  /// all linked details from its visible slice. For custom layers use [#bind] directly.
  public LiveContent overview(
      BrowserRoot root,
      SeriesChart<?> chart,
      SeriesView<?> view,
      CssColor accent,
      LongFunction<String> format) {
    var plot = chart.plot();
    var viewport = view.viewport();
    if (Double.compare(svgWidth, plot.width()) != 0 || !plot.window().equals(viewport.domain())) {
      throw new IllegalArgumentException("Use the full time domain and the brush's SVG width");
    }
    var selection =
        plot.range(viewport.window())
            .orElseThrow()
            .fill(accent)
            .attr("fill-opacity", ".18")
            .stroke(accent)
            .strokeWidth(CssLength.px(2))
            .nonScalingStroke();
    var range = ElementRef.anonymous();
    var window = viewport.window();
    var summary = "Selected " + format.apply(window.start()) + " to " + format.apply(window.end());
    // Keep the polite region mounted before the first key press. A moving live window updates
    // only the ordinary text, so every refresh need not interrupt a reader.
    var label =
        Elements.div(
                Elements.span(view.following() ? summary : ""),
                Elements.span(view.following() ? "" : summary).role(Role.STATUS))
            .id(range)
            .tabularNums();
    return Live.compose(at ->
        Elements.div(
            label,
            chart.layout(
                Optional.empty(),
                svg -> {
                  var keys = ElementRef.anonymous();
                  svg.ariaDescribedBy(range, keys)
                      .cursor(Cursor.GRAB)
                      .on(
                          State.FOCUS_VISIBLE,
                          s -> s.outline(Border.solid(CssLength.px(2), accent)))
                      .child(selection);
                  return Elements.div(
                          Elements.span(
                                  "Use arrows to pan, plus and minus to zoom, Home to reset and Escape to cancel a drag.")
                              .id(keys)
                              .visuallyHidden(),
                          at.place(bind(root, svg, view)),
                          overlay().bg(accent).opacity(.3))
                      .relative();
                })));
  }

  /// Installs pointer capture, cancellation and navigation. Changes and taps invalidate the root. A
  /// move only updates the CSS preview. Arrow keys pan, +/- zoom, Home resets. Alt+wheel zooms
  /// toward the cursor. Other wheel events and pinch gestures retain their browser defaults.
  public LiveElement bind(BrowserRoot root, TagElement host, TimeNavigation navigation) {
    var services = root.services();
    var element =
        host.toTagElement().id(surface).tabIndex(0).touchAction(TouchAction.PAN_Y_PINCH_ZOOM);
    if (svgWidth == 0) {
      element.attr("dir", "ltr").styles(PREVIEW);
    }
    return LiveElement.of(element)
        .on(Events.POINTERDOWN, e -> begin(root, e, navigation.viewport()))
        .on(Events.POINTERMOVE, e -> move(services, e))
        .on(Events.POINTERUP, e -> finish(root, e, navigation))
        .on(Events.POINTERCANCEL, e -> cancel(e.pointerId()))
        .on(Events.LOSTPOINTERCAPTURE, e -> cancel(e.pointerId()))
        .on(Events.BLUR, _ -> cancel())
        .on(Events.KEYDOWN, e -> key(root, e, navigation))
        .on(Events.WHEEL, e -> wheel(root, e, navigation))
        .child(Live.effect("time-brush", owner -> owner.onDispose(this::cancel)));
  }

  private void begin(BrowserRoot root, PointerEvent e, TimeViewport view) {
    if (drag != null || !e.isPrimary() || e.button() != 0) {
      return;
    }
    var services = root.services();
    var at = point(services, e.clientX(), e.clientY());
    if (at.isEmpty()) {
      return;
    }
    // Retire the exact nodes that received capture and styles, even after a keyed replacement.
    var target = services.element(surface).hold().orElseThrow();
    var overlay = svgWidth == 0 ? target : services.element(preview).hold().orElse(null);
    int id = e.pointerId();
    services.element(surface).focus();
    services.element(surface).capturePointer(id);
    drag =
        new Drag(
            id,
            e.clientX(),
            e.clientY(),
            time(view.domain(), at.orElseThrow()),
            view,
            services.previewFrame(),
            target,
            overlay);
  }

  private void move(BrowserServices services, PointerEvent e) {
    var active = drag;
    if (active == null || active.id() != e.pointerId()) {
      return;
    }
    var overlay = active.overlay();
    if (overlay == null) {
      return;
    }
    double x = e.clientX();
    double y = e.clientY();
    active
        .frame()
        .submit(() ->
            point(services, x, y)
                .ifPresent(p -> {
                  // Show the range that releasing here would commit.
                  var view = active.view();
                  var domain = view.domain();
                  var mark =
                      view.selection(active.start(), time(domain, p)).flatMap(domain::clip);
                  overlay.previewNumber(START, mark.map(TimeWindow.Mark::offset).orElse(0.0));
                  overlay.previewNumber(WIDTH, mark.map(TimeWindow.Mark::length).orElse(0.0));
                }));
  }

  private void finish(BrowserRoot root, PointerEvent e, TimeNavigation navigation) {
    var active = drag;
    if (active == null || active.id() != e.pointerId()) {
      return;
    }
    var at = point(root.services(), e.clientX(), e.clientY());
    cancel();
    var view = navigation.viewport();
    if (at.isEmpty() || !active.view().domain().equals(view.domain())) {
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
    commit(root, navigation, next);
  }

  private Optional<SvgPoint> point(BrowserServices services, double x, double y) {
    if (svgWidth > 0) {
      return services.element(surface).svgPoint(x, y);
    }
    var box = services.element(surface).bounds();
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
      active.release();
    }
  }

  private void key(BrowserRoot root, KeyboardEvent e, TimeNavigation navigation) {
    if (e.composing() || e.ctrlKey() || e.metaKey() || e.altKey()) {
      return;
    }
    if (drag != null) {
      if (e.key().equals("Escape")) {
        cancel();
      }
      return;
    }
    var view = navigation.viewport();
    long stride = Math.max(1, view.window().duration() / view.step() / 10);
    var next =
        switch (e.key()) {
          case "ArrowLeft" -> view.panBuckets(-stride);
          case "ArrowRight" -> view.panBuckets(stride);
          case "+", "=" -> view.zoom(2, .5);
          case "-" -> view.zoom(.5, .5);
          case "Home" -> view.reset();
          default -> null;
        };
    if (next != null) {
      e.preventDefault();
      commit(root, navigation, next);
    }
  }

  private void wheel(BrowserRoot root, WheelEvent e, TimeNavigation navigation) {
    if (drag != null || !e.altKey() || e.ctrlKey() || e.metaKey() || e.deltaY() == 0) {
      return;
    }
    var at = point(root.services(), e.clientX(), e.clientY());
    if (at.isEmpty()) {
      return;
    }
    e.preventDefault();
    var view = navigation.viewport();
    double turn =
        e.deltaY()
            * switch (e.deltaMode()) {
              case PIXEL -> .002;
              case LINE -> .04;
              case PAGE -> .5;
            };
    long time = time(view.domain(), at.orElseThrow());
    commit(root, navigation, zoom.turn(view, Math.clamp(turn, -1, 1), time));
  }

  private static void commit(BrowserRoot root, TimeNavigation navigation, TimeViewport next) {
    if (!next.equals(navigation.viewport())) {
      root.update(() -> navigation.navigate(next)).run();
    }
  }
}
