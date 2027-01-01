package dev.nthings.site.lab.otlp;

import static dev.nthings.site.lab.BenchFrame.choice;
import static dev.nthings.site.lab.otlp.TraceView.time;
import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

import module dev.nthings.tessera;
import module dev.nthings.tessera.browser;
import module java.base;

import dev.nthings.otlp4j.model.Span;
import dev.nthings.otlp4j.model.SpanId;
import dev.nthings.otlp4j.model.TracesData;
import dev.nthings.site.design.Look;
import dev.nthings.site.lab.otlp.TraceIndex.Row;
import org.jspecify.annotations.Nullable;

/// One inspection session. The ruler always shows the whole trace. The rows show the selected time
/// window and retain the actual durations even for spans beyond its edges.
final class TracePlot {
  final TraceIndex index;
  private final ElementRef instructions = ElementRef.scoped("trace-keys");
  private final LinkedSelection<Interval<Row>> selection;
  private final IntervalPlot<Row> plot;
  private final TimeBrush brush;
  private final TimeNavigation range;
  private @Nullable Inspection inspection;

  private @Nullable WireSize size;

  WireSize size(TracesData delivery) {
    if (size == null || size.delivery != delivery) {
      size = new WireSize(delivery);
    }
    return size;
  }

  private record Inspection(
      @Nullable TracesData received, String id, boolean bytes, Content content) {}

  /// Holding the byte view open must not re-encode protobuf on every traffic update.
  Content inspect(Journey journey, boolean bytes, Supplier<Content> render) {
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
    range = TimeNavigation.full(index.full);
    plot = new IntervalPlot<>(index.series, index.full, 1000, 8);
    brush = TimeBrush.svg(plot, (_, row) -> selection.select(row));
  }

  Interval<Row> selected() {
    return selection.selected();
  }

  Content chart(Set<SpanId> pending) {
    var active = selection.highlighted();
    var panel = div().attr("class", "plot").mt(rem(1));
    panel.child(Live.when(_ -> calls(active)));
    panel.child(overview(active).key(Journey.id(index.sent).toString()));
    panel.child(Live.when(_ -> controls()));
    var list = ol().attr("class", "waterfall").ariaLabel("Spans");
    for (var item : index.series.rows()) {
      list.child(
          li(bar(item, active, pending.contains(item.value().span().spanId()))).key(item.key()));
    }
    panel.child(list);
    if (index.duplicates > 0) {
      panel.child(p("Repeated span IDs omitted · " + index.duplicates));
    }
    panel.child(Live.when(_ -> context()));
    return panel;
  }

  private Content context() {
    var parent = index.parent(selected());
    var outside = range.viewport().window().clip(selected()).isEmpty();
    if (parent.isPresent() || outside) {
      var context = div().flex().flexWrap().itemsCenter().gap(rem(.5)).mt(rem(.75));
      parent.ifPresent(row ->
          context.child(
              choice("Parent · " + row.value().span().name())
                  .onClick(() -> selection.select(row))));
      if (outside) {
        context.child(strong("Outside the visible range"));
      }
      return context;
    }
    return empty();
  }

  private Content linked(TagElement button, Interval<Row> row) {
    return Live.when(
        () -> button.boolAttr("disabled"),
        root ->
            new LinkedMarks<>(root, selection)
                .bind(button, row)
                .onClick(() -> selection.select(row)));
  }

  private Content calls(Interval<Row> active) {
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
      calls.child(linked(link, first));
    }
    return calls;
  }

  private Content overview(Interval<Row> active) {
    var svg =
        plot.svg("Full trace overview")
            .block()
            .inlineSize(pct(100))
            .blockSize(rem(4))
            .bg(Look.PACKAGE);
    var full = index.full;
    var window = range.viewport().window();
    svg.child(plot.range(window).orElseThrow().fill(Look.GRID));
    var ticks = full.ticks(4, TracePlot::at);
    var axis = PlotFrame.labels(ticks).fontSize(rem(.875)).tabularNums();
    for (var tick : ticks) {
      if (tick.position() > 0 && tick.position() < 1) {
        svg.child(plot.rule(tick.value()).stroke(Look.PACKAGE_EDGE));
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
        Live.when(
            () -> svg,
            root -> {
              svg.ariaDescribedBy(instructions)
                  .cursor(Cursor.GRAB)
                  .on(State.FOCUS_VISIBLE, s -> s.outline(Border.solid(px(2), Look.SIGNAL_LINE)));
              return brush.bind(root, svg, range);
            });
    var frame = div(surface).relative().border(Border.hairline(Look.PACKAGE_EDGE));
    frame.child(Live.when(_ -> brush.overlay().bg(Look.SIGNAL).opacity(.65)));
    return div(axis, frame).mt(rem(.75));
  }

  private Content controls() {
    var zoom = choice("Zoom to span");
    var item = selected();
    if (item.duration() == 0) {
      zoom.boolAttr("disabled");
    }
    return div(
            Live.when(root ->
                LiveElement.of(div().fontSize(rem(.875)).accentColor(Look.TRACE))
                    .child(
                        new TimeControls(range, TracePlot::at)
                            .endpoints("Start of visible range", "End of visible range"))),
            div(
                    zoom.onClick(
                        () -> range.navigate(range.viewport().brush(item.start(), item.end()))),
                    choice("Reset range").onClick(() -> range.navigate(range.viewport().reset())),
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

  static String at(long nanos) {
    return time(Duration.ofNanos(nanos));
  }

  private Content bar(Interval<Row> item, Interval<Row> active, boolean pending) {
    var row = item.value();
    var span = row.span();
    var failed = span.status().code() == Span.Status.Code.ERROR;
    var track = span().attr("class", "track").ariaHidden(true).bg(Look.GRID);
    range
        .viewport()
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
                        s.insetInlineStart(min(pct(mark.offset() * 100), pct(100).minus(px(3))))
                            .inlineSize(pct(mark.length() * 100)))));
    var control =
        choice("")
            .children(
                span(
                        span(span.name()).attr("class", "name"),
                        span(row.service() + (pending ? " · pending" : ""))
                            .attr("class", "service"))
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
    return linked(control, item);
  }
}
