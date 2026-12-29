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
import dev.nthings.tessera.components.Icon;
import dev.nthings.tessera.core.*;
import dev.nthings.tessera.css.*;
import dev.nthings.tessera.visualization.*;
import java.time.Duration;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/// One inspection session. The ruler always shows the whole trace. The rows show the selected time
/// window and retain the actual durations even for spans beyond its edges.
final class TracePlot {
  final TraceIndex index;
  private final ElementRef ruler = ElementRef.scoped("ruler");
  private final ElementRef instructions = ElementRef.scoped("trace-keys");
  private final LinkedSelection<Interval<Row>> selection;
  private final IntervalPlot<Row> plot;
  private final TimeBrush brush;
  private TimeViewport viewport;
  private @Nullable Inspection inspection;

  private record Inspection(
      @Nullable TracesData received, String id, boolean bytes, IntoElement content) {}

  /// Holding the byte view open must not re-encode protobuf on every traffic update.
  IntoElement inspect(Journey journey, boolean bytes, Supplier<IntoElement> render) {
    if (inspection == null
        || inspection.received() != journey.received()
        || !inspection.id().equals(selected().key())
        || inspection.bytes() != bytes) {
      inspection = new Inspection(journey.received(), selected().key(), bytes, render.get());
    }
    return inspection.content();
  }

  TracePlot(TraceIndex index) {
    this.index = index;
    selection = new LinkedSelection<>(index.series.rows().getFirst());
    viewport = TimeViewport.full(index.full);
    plot = new IntervalPlot<>(index.series, index.full, 1000, 8);
    brush =
        TimeBrush.svg(
            ruler,
            plot.width(),
            ElementRef.scoped("preview"),
            (_, point) -> plot.pick(point.x(), point.y()).ifPresent(selection::select));
  }

  Interval<Row> selected() {
    return selection.selected();
  }

  IntoElement chart(Wiring wiring) {
    var live = wiring != Wiring.INERT;
    var active = selection.highlighted();
    var panel = div().attr("class", "plot").mt(rem(1));
    if (live) {
      panel.child(calls(wiring, active));
    }
    panel.child(overview(wiring, active).key(Journey.id(index.sent)));
    if (live) {
      panel.child(controls(wiring));
    }
    var list = ol().attr("class", "waterfall").ariaLabel("Spans");
    for (var item : index.series.rows()) {
      list.child(li(bar(wiring, item, active)).key(item.key()));
    }
    panel.child(list);
    if (index.duplicates > 0) {
      panel.child(p("Repeated span IDs omitted · " + index.duplicates));
    }
    if (live) {
      var parent = index.parent(selected());
      var outside = viewport.window().clip(selected()).isEmpty();
      if (parent.isPresent() || outside) {
        var context = div().flex().flexWrap().itemsCenter().gap(rem(.5)).mt(rem(.75));
        parent.ifPresent(row ->
            context.child(
                wiring.button(
                    choice("Parent · " + row.value().span().name()), () -> selection.select(row))));
        if (outside) {
          context.child(strong("Outside the visible range"));
        }
        panel.child(context);
      }
    }
    return panel;
  }

  private IntoElement linked(Wiring wiring, TagElement button, Interval<Row> row) {
    if (wiring == Wiring.INERT) {
      return button.boolAttr("disabled");
    }
    return wiring.enhance(
        button,
        (root, tag) ->
            LiveElement.of(tag)
                .highlight(root, selection, row)
                .onClick(root.update(() -> selection.select(row))));
  }

  private IntoElement calls(Wiring wiring, Interval<Row> active) {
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
      var first = index.series.find(call.first()).orElseThrow();
      var link =
          choice(label)
              .tooltip(t ->
                  t.text(
                          first.value().span().name()
                              + " · "
                              + at(first.start())
                              + " – "
                              + at(first.end()))
                      .px(rem(.75))
                      .py(rem(.375))
                      .tabularNums());
      if (selected().value().service().equals(edge.service())) {
        link.ariaCurrent(AriaCurrent.TRUE);
      } else if (active.value().service().equals(edge.service())) {
        link.attr("data-preview", "");
      }
      calls.child(linked(wiring, link, first));
    }
    return calls;
  }

  private IntoElement overview(Wiring wiring, Interval<Row> active) {
    var live = wiring != Wiring.INERT;
    var svg =
        plot.svg("Full trace overview")
            .id(ruler)
            .block()
            .inlineSize(pct(100))
            .blockSize(rem(4))
            .bg(Look.PACKAGE);
    if (live) {
      svg.tabIndex(0)
          .ariaDescribedBy(instructions)
          .cursor(Cursor.GRAB)
          .touchAction(TouchAction.PAN_Y_PINCH_ZOOM)
          .on(State.FOCUS_VISIBLE, s -> s.outline(Border.solid(px(2), Look.SIGNAL_LINE)));
    }
    var full = index.full;
    var window = viewport.window();
    var left = full.fraction(window.start());
    var right = full.fraction(window.end());
    svg.child(
        Icon.rect(left * plot.width(), 0, (right - left) * plot.width(), plot.height(), 0)
            .fill(Look.GRID));
    var axis = small().attr("class", "scale").relative().block().blockSize(rem(1.5)).tabularNums();
    for (var tick : full.ticks(4, TracePlot::at)) {
      var x = tick.position();
      var label =
          span(tick.label())
              .absolute()
              .whiteSpace(WhiteSpace.NOWRAP)
              .transform(Transform.translateX(pct(x == 0 ? 0 : x == 1 ? -100 : -50)))
              .live(s -> s.insetInlineStart(pct(100 * x)));
      axis.child(label);
      if (x > 0 && x < 1) {
        svg.child(Icon.rect(x * plot.width(), 0, 1, plot.height(), 0).fill(Look.PACKAGE_EDGE));
      }
    }
    for (var bar : plot.bars()) {
      var row = bar.row();
      var color =
          row.value().span().status().code() == Span.Status.Code.ERROR
              ? Tokens.STATUS_DANGER
              : row == selected()
                  ? Look.SIGNAL_LINE
                  : row.value().service().equals(active.value().service()) ? Look.PAD : Look.TRACE;
      var mark = bar.rect().fill(color);
      if (row == selected()) {
        mark.stroke(Look.SIGNAL_LINE).strokeWidth(px(1.5));
      } else if (row == active) {
        mark.stroke(Look.PAD).strokeWidth(px(2));
      } else if (active != selected()) {
        mark.opacity(.6);
      }
      svg.child(mark);
    }
    var surface =
        wiring.enhance(
            svg,
            (root, tag) ->
                brush.bind(root, LiveElement.of(tag), viewport, next -> viewport = next));
    var frame = div(surface).relative().border(Border.hairline(Look.PACKAGE_EDGE));
    if (live) {
      frame.child(brush.overlay().bg(Look.SIGNAL).opacity(.65));
    }
    return div(axis, frame).mt(rem(.75));
  }

  private IntoElement controls(Wiring wiring) {
    var zoom = choice("Zoom to span");
    var item = selected();
    if (item.duration() == 0) {
      zoom.boolAttr("disabled");
    }
    return div(
            div(
                    endpoint(wiring, "Start", TimeSlider.START, viewport.window().start()),
                    endpoint(wiring, "End", TimeSlider.END, viewport.window().end()))
                .grid()
                .gridColumns(TrackList.equal(2))
                .gap(rem(1)),
            div(
                    wiring.button(zoom, () -> viewport = viewport.brush(item.start(), item.end())),
                    wiring.button(choice("Reset range"), () -> viewport = viewport.reset()),
                    small("Tap a span · Drag to zoom · Escape cancels")
                        .textColor(Tokens.TEXT_MUTED))
                .flex()
                .flexWrap()
                .gap(rem(.5))
                .itemsCenter(),
            small(
                    "On the overview, use + or − to zoom, arrows to pan and Home to reset. Alt + wheel zooms at the pointer.")
                .id(instructions)
                .textColor(Tokens.TEXT_MUTED))
        .grid()
        .gap(rem(.5))
        .mt(rem(.5));
  }

  private IntoElement endpoint(Wiring wiring, String name, TimeSlider end, long value) {
    var field =
        input(InputType.RANGE)
            .ariaLabel(name + " of visible range")
            .inlineSize(pct(100))
            .accentColor(Look.TRACE);
    return label(
            small(name + " · " + at(value)),
            wiring.enhance(
                field, (_, tag) -> end.bind(tag, viewport, TracePlot::at, next -> viewport = next)))
        .minInlineSize(zero())
        .tabularNums();
  }

  static String at(long nanos) {
    return time(Duration.ofNanos(nanos));
  }

  private IntoElement bar(Wiring wiring, Interval<Row> item, Interval<Row> active) {
    var row = item.value();
    var span = row.span();
    var failed = span.status().code() == Span.Status.Code.ERROR;
    var track = span().attr("class", "track").ariaHidden(true).bg(Look.GRID);
    viewport
        .window()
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
    if (item == selected()) {
      control.ariaCurrent(AriaCurrent.TRUE);
    } else if (row.service().equals(active.value().service())) {
      control.attr("data-related", "");
    }
    if (item == active && active != selected()) {
      control.attr("data-preview", "");
    }
    return linked(wiring, control, item);
  }
}
