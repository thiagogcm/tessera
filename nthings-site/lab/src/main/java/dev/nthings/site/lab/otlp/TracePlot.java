package dev.nthings.site.lab.otlp;

import static dev.nthings.site.lab.BenchFrame.choice;
import static dev.nthings.site.lab.otlp.TraceView.time;
import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

import dev.nthings.otlp4j.model.Span;
import dev.nthings.otlp4j.model.TracesData;
import dev.nthings.site.design.Look;
import dev.nthings.site.lab.Wiring;
import dev.nthings.site.lab.otlp.TraceIndex.Row;
import dev.nthings.tessera.browser.*;
import dev.nthings.tessera.core.*;
import dev.nthings.tessera.css.*;
import dev.nthings.tessera.visualization.Interval;
import dev.nthings.tessera.visualization.TimeWindow;
import java.time.Duration;
import java.util.OptionalLong;
import java.util.function.LongConsumer;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/// One inspection session. The ruler always shows the whole trace. The rows show the selected time
/// window and retain the actual durations even for spans beyond its edges.
final class TracePlot {
  private static final int UNITS = 1000;
  private static final int PITCH = 8;
  private static final int DRAG_THRESHOLD = 4;
  private static final CustomProperty START = CustomProperty.named("range-start");
  private static final CustomProperty WIDTH = CustomProperty.named("range-width");
  private final ElementRef ruler = ElementRef.scoped("ruler");
  private final ElementRef overlay = ElementRef.scoped("preview");
  final TraceIndex index;
  private Interval<Row> selected;
  private TimeWindow window;

  private record Drag(int id, double clientX, long start, BrowserServices.PreviewFrame frame) {}

  private @Nullable Drag drag;
  private @Nullable Inspection inspection;

  private record Inspection(
      @Nullable TracesData received, String id, boolean bytes, IntoElement content) {}

  /// Holding the byte view open must not re-encode protobuf on every traffic update.
  IntoElement inspect(Journey journey, boolean bytes, Supplier<IntoElement> render) {
    if (inspection == null
        || inspection.received() != journey.received()
        || !inspection.id().equals(selected.key())
        || inspection.bytes() != bytes) {
      inspection = new Inspection(journey.received(), selected.key(), bytes, render.get());
    }
    return inspection.content();
  }

  TracePlot(TraceIndex index) {
    this.index = index;
    selected = index.series.rows().getFirst();
    window = index.full;
  }

  Interval<Row> selected() {
    return selected;
  }

  IntoElement chart(Wiring wiring) {
    var live = wiring != Wiring.INERT;
    var plot = div().attr("class", "plot").mt(rem(1));
    if (live) {
      plot.child(calls(wiring));
    }
    plot.child(overview(wiring).key(Journey.id(index.sent)));
    if (live) {
      plot.child(controls(wiring));
    }
    var list = ol().attr("class", "waterfall").ariaLabel("Spans");
    for (var item : index.series.rows()) {
      list.child(li(bar(wiring, item)).key(item.key()));
    }
    plot.child(list);
    if (index.duplicates > 0) {
      plot.child(p("Repeated span IDs omitted · " + index.duplicates));
    }
    if (live) {
      var context = div().flex().flexWrap().itemsCenter().gap(rem(.5)).mt(rem(.75));
      index
          .parent(selected)
          .ifPresent(parent ->
              context.child(
                  wiring.button(
                      choice("Parent · " + parent.value().span().name()),
                      () -> selected = parent)));
      if (window.clip(selected).isEmpty()) {
        context.child(strong("Outside the visible range"));
      }
      if (index.parent(selected).isPresent() || window.clip(selected).isEmpty()) {
        plot.child(context);
      }
    }
    return plot;
  }

  private IntoElement calls(Wiring wiring) {
    var calls =
        div()
            .role(Role.GROUP)
            .ariaLabel("Service calls in this trace")
            .flex()
            .flexWrap()
            .gap(rem(.5));
    for (var call : index.calls) {
      var edge = call.edge();
      var label =
          (edge.caller().isEmpty() ? "" : edge.caller() + " → ")
              + edge.service()
              + (call.count() > 1 ? " × " + call.count() : "");
      var link = choice(label);
      if (selected.value().service().equals(edge.service())) {
        link.ariaCurrent(AriaCurrent.TRUE);
      }
      calls.child(
          wiring.button(link, () -> selected = index.series.find(call.first()).orElseThrow()));
    }
    return calls;
  }

  private IntoElement overview(Wiring wiring) {
    var live = wiring != Wiring.INERT;
    var count = index.series.rows().size();
    var height = (count + 1) * PITCH;
    var svg =
        el(SvgTag.SVG)
            .id(ruler)
            .attr("viewBox", "0 0 " + UNITS + " " + height)
            .attr("preserveAspectRatio", "none")
            .ariaLabel("Full trace overview")
            .block()
            .inlineSize(pct(100))
            .blockSize(rem(4))
            .bg(Look.PACKAGE)
            .touchAction(TouchAction.PAN_Y_PINCH_ZOOM);
    if (live) {
      svg.tabIndex(0).cursor(Cursor.GRAB);
    }
    var full = index.full;
    var left = full.fraction(window.start());
    var right = full.fraction(window.end());
    svg.child(rect(left, right - left, 0, height, Look.GRID));
    for (int i = 1; i < 4; i++) {
      svg.child(rect(i / 4.0, .001, 0, height, Look.PACKAGE_EDGE).opacity(.4));
    }
    int y = PITCH / 2 + 1;
    for (var row : index.series.rows()) {
      var mark = full.clip(row).orElseThrow();
      var color =
          row.value().span().status().code() == Span.Status.Code.ERROR
              ? Tokens.STATUS_DANGER
              : row == selected
                  ? Look.SIGNAL_LINE
                  : row.value().service().equals(selected.value().service())
                      ? Look.PAD
                      : Look.TRACE;
      svg.child(rect(mark.offset(), mark.length(), y, 5, color));
      if (row == selected) {
        svg.child(rect(mark.offset(), mark.length(), y + 5, 2, Look.SIGNAL));
      }
      y += PITCH;
    }
    var ghost =
        div()
            .id(overlay)
            .ariaHidden(true)
            .absolute()
            .pointerEventsNone()
            .insetBlockStart(zero())
            .insetBlockEnd(zero())
            .bg(Look.SIGNAL)
            .opacity(.65)
            .styles(s ->
                s.customProperty(START, CssNumber.of(0)).customProperty(WIDTH, CssNumber.of(0)))
            .insetInlineStart(pct(100).times(CssNumber.property(START)))
            .inlineSize(pct(100).times(CssNumber.property(WIDTH)));
    var plot = live ? wiring.enhance(svg, this::bind) : svg;
    return div(
            div(
                    small("0 ms"),
                    small(live ? "Tap a span · Drag to zoom" : "Full trace"),
                    small(at(full.end())))
                .flex()
                .justifyBetween()
                .tabularNums(),
            div(plot, ghost).relative().border(Border.hairline(Look.PACKAGE_EDGE)))
        .mt(rem(.75));
  }

  private static long offset(double from) {
    return Math.min(UNITS - 1, Math.round(UNITS * from));
  }

  private static long width(double length) {
    return Math.max(1, Math.round(UNITS * length));
  }

  private static TagElement rect(double from, double length, int y, int height, CssColor color) {
    return el(SvgTag.RECT)
        .attr("x", "" + offset(from))
        .attr("width", "" + width(length))
        .attr("y", "" + y)
        .attr("height", "" + height)
        .attr("fill", "currentColor")
        .textColor(color);
  }

  private IntoElement controls(Wiring wiring) {
    var zoom = choice("Zoom to span");
    if (selected.duration() == 0) {
      zoom.boolAttr("disabled");
    }
    return div(
            div(
                    endpoint(
                        wiring,
                        "Start",
                        0,
                        window.end() - 1,
                        window.start(),
                        n -> window = new TimeWindow(n, window.end())),
                    endpoint(
                        wiring,
                        "End",
                        window.start() + 1,
                        index.full.end(),
                        window.end(),
                        n -> window = new TimeWindow(window.start(), n)))
                .grid()
                .gridColumns(TrackList.equal(2))
                .gap(rem(1)),
            div(
                    wiring.button(
                        zoom, () -> window = new TimeWindow(selected.start(), selected.end())),
                    wiring.button(choice("Reset range"), () -> window = index.full),
                    small("Escape cancels a drag").textColor(Tokens.TEXT_MUTED))
                .flex()
                .flexWrap()
                .gap(rem(.5))
                .itemsCenter())
        .grid()
        .gap(rem(.5))
        .mt(rem(.5));
  }

  private IntoElement endpoint(
      Wiring wiring, String name, long min, long max, long value, LongConsumer set) {
    var description = ElementRef.scoped("range-" + name);
    var field =
        input(InputType.RANGE)
            .attr("min", "" + min)
            .attr("max", "" + max)
            .attr("step", "any")
            .ariaLabel(name + " of visible range")
            .ariaDescribedBy(description)
            .inlineSize(pct(100))
            .accentColor(Look.TRACE);
    return label(
            small(name + " · " + at(value)).id(description),
            wiring.edit(
                field, "" + value, text -> set.accept(Math.round(Double.parseDouble(text)))))
        .minInlineSize(zero())
        .tabularNums();
  }

  static String at(long nanos) {
    return time(Duration.ofNanos(nanos));
  }

  private IntoElement bar(Wiring wiring, Interval<Row> item) {
    var row = item.value();
    var span = row.span();
    var failed = span.status().code() == Span.Status.Code.ERROR;
    var track = span().attr("class", "track").ariaHidden(true).bg(Look.GRID);
    window
        .clip(item)
        .ifPresent(mark ->
            track.child(
                span()
                    .attr("class", failed ? "extent failed" : "extent")
                    .on(
                        Media.FORCED_COLORS,
                        s -> s.borderBlockStart(Border.solid(px(4), Look.RULE)))
                    .live(s ->
                        s.insetInlineStart(
                                CssLength.min(pct(mark.offset() * 100), pct(100).minus(px(3))))
                            .inlineSize(pct(mark.length() * 100)))));
    var control =
        choice("")
            .children(
                span(
                        span(span.name()).attr("class", "name"),
                        span(row.service()).attr("class", "service"))
                    .attr("class", "label depth" + Math.min(row.depth(), 4)),
                track,
                span((failed ? "Error, " : "") + time(span.duration()))
                    .attr("class", failed ? "time failed" : "time"));
    if (item == selected) {
      control.ariaCurrent(AriaCurrent.TRUE);
    } else if (row.service().equals(selected.value().service())) {
      control.attr("data-related", "");
    }
    return wiring.button(control, () -> selected = item);
  }

  private LiveContent bind(BrowserRoot root, LiveElement host) {
    var services = root.services();
    return host.on(
            Events.POINTERDOWN,
            e -> {
              if (drag != null || !e.isPrimary() || e.button() != 0) {
                return;
              }
              var start = pick(services, e.clientX(), e.clientY());
              if (start.isEmpty()) {
                return;
              }
              services.focus(ruler);
              services.capturePointer(ruler, e.pointerId());
              drag =
                  new Drag(e.pointerId(), e.clientX(), start.getAsLong(), services.previewFrame());
            })
        .on(
            Events.POINTERMOVE,
            e -> {
              var active = drag;
              if (active == null || active.id() != e.pointerId()) {
                return;
              }
              var x = e.clientX();
              var y = e.clientY();
              active
                  .frame()
                  .submit(() ->
                      pick(services, x, y)
                          .ifPresent(end -> {
                            var start = index.full.fraction(active.start());
                            var stop = index.full.fraction(end);
                            services.previewNumber(overlay, START, Math.min(start, stop));
                            services.previewNumber(overlay, WIDTH, Math.abs(stop - start));
                          }));
            })
        .on(
            Events.POINTERUP,
            e -> {
              var active = drag;
              if (active == null || active.id() != e.pointerId()) {
                return;
              }
              var x = e.clientX();
              var y = e.clientY();
              cancel(services, active.id());
              if (Math.abs(x - active.clientX()) < DRAG_THRESHOLD) {
                services.svgPoint(ruler, x, y).ifPresent(point -> selectAt(root, point));
                return;
              }
              var stop = pick(services, x, y);
              stop.ifPresent(end -> {
                if (end != active.start()) {
                  root.update(() ->
                          window =
                              new TimeWindow(
                                  Math.min(active.start(), end), Math.max(active.start(), end)))
                      .run();
                }
              });
            })
        .on(Events.POINTERCANCEL, e -> cancel(services, e.pointerId()))
        .on(Events.LOSTPOINTERCAPTURE, e -> cancel(services, e.pointerId()))
        .on(
            Events.BLUR,
            _ -> {
              if (drag != null) {
                cancel(services, drag.id());
              }
            })
        .on(
            Events.KEYDOWN,
            e -> {
              if (e.key().equals("Escape") && drag != null) {
                cancel(services, drag.id());
              }
            });
  }

  private void selectAt(BrowserRoot root, SvgPoint point) {
    int row = (int) Math.floor(point.y() / PITCH - 0.5);
    if (row < 0 || row >= index.series.rows().size()) {
      return;
    }
    var item = index.series.rows().get(row);
    var mark = index.full.clip(item).orElseThrow();
    // Use the painted geometry, including the minimum target for an instantaneous span.
    double left = offset(mark.offset());
    if (point.x() >= left && point.x() <= left + width(mark.length())) {
      root.update(() -> selected = item).run();
    }
  }

  private OptionalLong pick(BrowserServices services, double x, double y) {
    var point = services.svgPoint(ruler, x, y);
    return point.isEmpty()
        ? OptionalLong.empty()
        : OptionalLong.of(index.full.timeAt(point.get().x() / UNITS));
  }

  private void cancel(BrowserServices services, int id) {
    if (drag == null || drag.id() != id) {
      return;
    }
    discard();
    services.clearPreview(overlay, START);
    services.clearPreview(overlay, WIDTH);
    services.releasePointer(ruler, id);
  }

  /// A different trace replaces the entire keyed SVG and with it any native capture.
  void discard() {
    if (drag != null) {
      drag.frame().cancel();
      drag = null;
    }
  }
}
