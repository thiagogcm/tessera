package dev.nthings.site.diagram;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.px;
import static dev.nthings.tessera.css.CssLength.rem;

import dev.nthings.site.design.Look;
import dev.nthings.site.diagram.Layout.Point;
import dev.nthings.site.diagram.Mermaid.Step;
import dev.nthings.site.ui.Svg;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.SvgTag;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.*;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.DocumentScope;
import dev.nthings.tessera.document.PageScript;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/// A Mermaid diagram drawn at build time in the site's own hand: packages, pads and wires that bend
/// at 45 degrees. A chart too wide for the text is also laid out downward, and the page shows the
/// one that fits. On a phone, a sequence is a list of its exchanges. A button opens the drawing
/// over the whole screen.
public record Diagram(String description, List<Drawing> drawings, List<Exchange> exchanges)
    implements DocumentScope {
  /// One step of a sequence: who speaks to whom, or no one for a note or a repeated part.
  public record Exchange(String between, String text) {}

  private static final PageScript EXPAND =
      PageScript.fromResource("expand", Diagram.class, "/dev/nthings/site/scripts/expand.js");

  /// One layout of the diagram, `width` pixels wide.
  public record Drawing(TagElement svg, double width) {}

  private static final Container FRAME = Container.named("diagram", Container.Type.INLINE_SIZE);

  /// How far a drawing shrinks to fit its column before the column scrolls instead.
  private static final double SMALLEST = 0.93;

  /// The width of the text column, in pixels.
  private static final int COLUMN = 736;

  /// Between the frame widths at which a chart can turn, in pixels.
  private static final int STEP = 40;

  private static final double CORNER = 9;

  /// The drawing of `source`, found in the page `name`.
  public static DocumentContent of(String name, String source) {
    try {
      if (Mermaid.isSequence(source)) {
        var sequence = Mermaid.sequence(source);
        return new Diagram(describe(sequence), List.of(draw(sequence)), exchanges(sequence));
      }
      var graph = Mermaid.graph(source);
      var layout = Layout.of(graph, graph.horizontal);
      var other = Layout.of(graph, !graph.horizontal);
      var drawings = new ArrayList<Drawing>();
      if (layout.width() <= COLUMN || layout.width() <= other.width()) {
        drawings.add(new Drawing(draw(graph, layout), layout.width()));
      }
      if (layout.width() > 420 && other.width() < layout.width()) {
        drawings.add(new Drawing(draw(graph, other), other.width()));
      }
      return new Diagram(describe(graph), drawings, List.of());
    } catch (IllegalArgumentException e) {
      throw new IllegalArgumentException(name + ": " + e.getMessage(), e);
    }
  }

  // --- What it says -------------------------------------------------------------------------

  private static String describe(Graph graph) {
    return graph.kind
        + ". "
        + graph.edges.stream()
            .map(edge ->
                name(graph, edge.from())
                    + " to "
                    + name(graph, edge.to())
                    + (edge.label().isEmpty() ? "" : " (" + edge.label() + ")"))
            .collect(Collectors.joining("; "))
            .replace('\n', ' ')
        + ".";
  }

  private static String name(Graph graph, String id) {
    var node = graph.node(id, null);
    return switch (node.shape) {
      case START -> "start";
      case END -> "end";
      default -> node.label;
    };
  }

  private static List<Exchange> exchanges(Mermaid.Sequence sequence) {
    var names = sequence.participants();
    var exchanges = new ArrayList<Exchange>();
    for (var step : sequence.steps()) {
      switch (step) {
        case Step.Message m ->
            exchanges.add(
                new Exchange(
                    m.from() == m.to()
                        ? names.get(m.from())
                        : names.get(m.from()) + " \u2192 " + names.get(m.to()),
                    m.text()));
        case Step.Note note -> exchanges.add(new Exchange("", note.text()));
        case Step.Loop loop -> exchanges.add(new Exchange("", "Repeat: " + loop.text()));
        case Step.LoopEnd _ -> {}
      }
    }
    return exchanges;
  }

  private static String describe(Mermaid.Sequence sequence) {
    var names = sequence.participants();
    return "Sequence diagram. "
        + sequence.steps().stream()
            .map(step ->
                switch (step) {
                  case Step.Message m ->
                      names.get(m.from()) + " to " + names.get(m.to()) + ": " + m.text();
                  case Step.Note note -> "Note: " + note.text();
                  case Step.Loop loop -> "Repeat " + loop.text();
                  case Step.LoopEnd _ -> "End of the loop";
                })
            .collect(Collectors.joining("; "))
        + ".";
  }

  // --- Drawing ------------------------------------------------------------------------------

  private static TagElement svg(double width, double height) {
    return Svg.drawing(Math.ceil(width), Math.ceil(height));
  }

  private static TagElement group(String kind) {
    return el(SvgTag.G).attr("class", kind);
  }

  private static TagElement line(double x, double y, String anchor, String text) {
    return el(SvgTag.TEXT)
        .attr("x", Svg.number(x))
        .attr("y", Svg.number(y))
        .attr("text-anchor", anchor)
        .text(text);
  }

  /// `lines` centered on `x`, `y`.
  private static List<TagElement> lines(double x, double y, List<String> lines) {
    var texts = new ArrayList<TagElement>();
    var top = y - lines.size() * Lettering.LINE / 2.0;
    for (var i = 0; i < lines.size(); i++) {
      texts.add(line(x, top + i * Lettering.LINE + 14.2, "middle", lines.get(i)));
    }
    return texts;
  }

  /// The route as path data, with each corner cut at 45 degrees. The end leaves room for an arrow.
  private static String route(List<Point> points, double arrow) {
    var path = new StringBuilder("M" + at(points.getFirst()));
    for (var i = 1; i < points.size(); i++) {
      var point = points.get(i);
      var before = points.get(i - 1);
      if (i == points.size() - 1) {
        path.append("L").append(at(toward(point, before, arrow)));
        break;
      }
      var after = points.get(i + 1);
      var cut = Math.min(CORNER, Math.min(length(before, point), length(point, after)) / 2);
      path.append("L").append(at(toward(point, before, cut)));
      path.append("L").append(at(toward(point, after, cut)));
    }
    return path.toString();
  }

  private static String at(Point point) {
    return Svg.number(point.x()) + " " + Svg.number(point.y());
  }

  private static double length(Point a, Point b) {
    return Math.hypot(a.x() - b.x(), a.y() - b.y());
  }

  /// The point `distance` away from `from` on the way to `to`.
  private static Point toward(Point from, Point to, double distance) {
    var length = length(from, to);
    return length == 0
        ? from
        : new Point(
            from.x() + (to.x() - from.x()) * distance / length,
            from.y() + (to.y() - from.y()) * distance / length);
  }

  private static TagElement arrow(Point tip, Point before) {
    var base = toward(tip, before, 9);
    var dx = (tip.y() - base.y()) / 9 * 4.5;
    var dy = (base.x() - tip.x()) / 9 * 4.5;
    return el(SvgTag.PATH)
        .attr("class", "pad")
        .attr(
            "d",
            "M"
                + at(tip)
                + "L"
                + at(new Point(base.x() + dx, base.y() + dy))
                + "L"
                + at(new Point(base.x() - dx, base.y() - dy))
                + "Z");
  }

  /// The pad where a wire leaves a box: a solid one, or an open one at the owning end.
  private static TagElement pad(Point at, Point next) {
    var end = toward(at, next, 5);
    var horizontal = at.y() == next.y();
    return horizontal
        ? Svg.rect(Math.min(at.x(), end.x()), at.y() - 3, 5, 6).attr("class", "pad")
        : Svg.rect(at.x() - 3, Math.min(at.y(), end.y()), 6, 5).attr("class", "pad");
  }

  private static TagElement draw(Graph graph, Layout layout) {
    var drawing = svg(layout.width(), layout.height());
    layout
        .groups()
        .forEach((id, box) ->
            drawing.children(
                Svg.rect(box.x(), box.y(), box.width(), box.height()).attr("class", "group"),
                line(box.x() + 14, box.y() + 24, "start", graph.groups.get(id))
                    .attr("class", "caption")));
    var numbers = List.copyOf(graph.nodes.keySet());
    for (var wire : layout.wires()) {
      var edge = wire.edge();
      var ends = "n" + numbers.indexOf(edge.from()) + " n" + numbers.indexOf(edge.to());
      var svg = group("edge").attr("data-ends", ends);
      drawing.child(svg);
      var route = wire.route();
      var last = route.getLast();
      var before = route.get(route.size() - 2);
      svg.child(
          Svg.path(route(route, edge.arrow() ? 7 : 0))
              .attr("class", edge.dashed() ? "wire dashed" : "wire"));
      if (graph.node(edge.from(), null).shape != Graph.Shape.START) {
        svg.child(pad(route.getFirst(), route.get(1)));
      }
      if (edge.arrow()) {
        svg.child(arrow(last, before));
      }
      count(svg, edge.fromCount(), route.getFirst(), route.get(1), 12);
      count(svg, edge.toCount(), last, before, 16);
      if (!edge.label().isEmpty()) {
        var text = List.of(edge.label().split("\n"));
        var width = Lettering.width(text) + 8;
        var height = text.size() * Lettering.LINE;
        svg.child(Svg.rect(wire.label().x(), wire.label().y(), width, height).attr("class", "gap"));
        svg.children(
            lines(wire.label().x() + width / 2, wire.label().y() + height / 2.0, text).stream()
                .map(label -> label.attr("class", "label")));
      }
    }
    for (var node : graph.nodes.values()) {
      var svg = group("node").attr("data-node", "n" + numbers.indexOf(node.id));
      drawing.child(svg);
      var box = layout.nodes().get(node.id);
      var x = box.x() + box.width() / 2;
      var y = box.y() + box.height() / 2;
      switch (node.shape) {
        case START -> svg.child(Svg.circle(x, y, 7).attr("class", "pad"));
        case END ->
            svg.children(
                Svg.circle(x, y, 8).attr("class", "ring"),
                Svg.circle(x, y, 3.5).attr("class", "pad"));
        case DECISION -> {
          var cut = box.height() / 2;
          svg.child(
              el(SvgTag.PATH)
                  .attr("class", "body")
                  .attr(
                      "d",
                      "M"
                          + Svg.number(box.x())
                          + " "
                          + Svg.number(y)
                          + "l"
                          + Svg.number(cut)
                          + " "
                          + Svg.number(-cut)
                          + "h"
                          + Svg.number(box.width() - 2 * cut)
                          + "l"
                          + Svg.number(cut)
                          + " "
                          + Svg.number(cut)
                          + "l"
                          + Svg.number(-cut)
                          + " "
                          + Svg.number(cut)
                          + "h"
                          + Svg.number(2 * cut - box.width())
                          + "Z"));
          svg.children(lines(x, y, node.lines()));
        }
        case BOX, NOTE -> {
          svg.child(
              Svg.rect(box.x(), box.y(), box.width(), box.height())
                  .attr("class", node.shape == Graph.Shape.NOTE ? "note" : "body"));
          svg.children(
              lines(x, y, node.lines()).stream()
                  .map(text ->
                      node.shape == Graph.Shape.NOTE ? text.attr("class", "on-note") : text));
        }
      }
    }
    return drawing;
  }

  private static void count(TagElement svg, String count, Point end, Point next, double away) {
    if (count.isEmpty()) {
      return;
    }
    var at = toward(end, next, away);
    svg.child(
        (end.y() == next.y()
                ? line(at.x(), at.y() - 5, end.x() < next.x() ? "start" : "end", count)
                : line(at.x() + 6, at.y() + 4, "start", count))
            .attr("class", "label"));
  }

  private static Drawing draw(Mermaid.Sequence sequence) {
    var names = sequence.participants();
    // Neighbors stand far enough apart for their names and for every message between them.
    var x = new double[names.size()];
    var half = names.stream().mapToDouble(name -> Lettering.width(name) / 2 + 13).toArray();
    x[0] = half[0] + 2;
    for (var i = 1; i < x.length; i++) {
      x[i] = x[i - 1] + half[i - 1] + half[i] + 18;
    }
    var right = 0.0;
    for (var span = 0; span < x.length; span++) {
      for (var step : sequence.steps()) {
        if (step instanceof Step.Message m && Math.abs(m.from() - m.to()) == span) {
          var last = Math.max(m.from(), m.to());
          var needed = Lettering.width(m.text()) + 26;
          if (span == 0) {
            if (last + 1 < x.length) {
              push(x, last + 1, needed + 26 - (x[last + 1] - x[last]));
            } else {
              right = Math.max(right, needed + 20);
            }
          } else {
            push(x, last, needed - (x[last] - x[Math.min(m.from(), m.to())]));
          }
        }
      }
    }
    var width = x[x.length - 1] + Math.max(half[x.length - 1], right) + 2;
    var wires = group("wires");
    var frames = new ArrayDeque<Double>();
    var y = 38 + 18.0;
    for (var step : sequence.steps()) {
      switch (step) {
        case Step.Message m when m.from() == m.to() -> {
          var from = x[m.from()];
          y += 24;
          wires.children(
              Svg.path("M" + Svg.number(from) + " " + Svg.number(y - 8) + "h12l6 6v8l-6 6h-5")
                  .attr("class", "wire"),
              arrow(new Point(from + 1, y + 12), new Point(from + 20, y + 12)),
              line(from + 26, y + 7, "start", m.text()).attr("class", "label"));
          y += 22;
        }
        case Step.Message m -> {
          y += 30;
          var from = x[m.from()];
          var to = x[m.to()];
          var ends = List.of(new Point(from, y), new Point(to, y));
          wires.children(
              Svg.path(route(ends, 7)).attr("class", m.reply() ? "wire dashed" : "wire"),
              pad(ends.getFirst(), ends.getLast()),
              arrow(ends.getLast(), ends.getFirst()),
              line((from + to) / 2, y - 7, "middle", m.text()).attr("class", "label"));
        }
        case Step.Note note -> {
          y += 18;
          var middle = (x[note.first()] + x[note.last()]) / 2;
          var wide = Math.max(Lettering.width(note.text()) + 24, x[note.last()] - x[note.first()]);
          wires.children(
              Svg.rect(middle - wide / 2, y, wide, 30).attr("class", "note"),
              line(middle, y + 20, "middle", note.text()).attr("class", "on-note"));
          y += 30;
        }
        case Step.Loop loop -> {
          y += 22;
          frames.push(y);
          wires.child(line(12, y + 20, "start", "Repeat: " + loop.text()).attr("class", "caption"));
          y += 22;
        }
        case Step.LoopEnd _ -> {
          y += 16;
          var top = frames.pop();
          wires.child(Svg.rect(1, top, width - 2, y - top).attr("class", "group"));
        }
      }
    }
    y += 26;
    var svg = svg(width, y);
    for (var position : x) {
      svg.child(
          Svg.path("M" + Svg.number(position) + " 38V" + Svg.number(y)).attr("class", "life"));
    }
    svg.child(wires);
    for (var i = 0; i < x.length; i++) {
      svg.child(Svg.rect(x[i] - half[i], 1, 2 * half[i], 36).attr("class", "body"));
      svg.children(lines(x[i], 19, List.of(names.get(i))));
    }
    return new Drawing(svg, width);
  }

  /// Moves column `from` and every one after it by `distance`, if that is to the right.
  private static void push(double[] columns, int from, double distance) {
    if (distance > 0) {
      for (var i = from; i < columns.length; i++) {
        columns[i] += distance;
      }
    }
  }

  // --- Look ---------------------------------------------------------------------------------

  @Override
  public String scopeName() {
    return "diagram";
  }

  /// As many nodes as a hover can trace, more than any drawing here has.
  private static final int TRACED = 24;

  @Override
  public void configureScope(ScopeStyle scope) {
    scope
        .root(s -> s.container(FRAME).relative().my(rem(1.75)))
        .select(
            ":scope > div",
            s ->
                s.py(rem(1.75))
                    .borderBlockStart(Border.hairline(Tokens.BORDER_SUBTLE))
                    .borderBlockEnd(Border.hairline(Tokens.BORDER_SUBTLE))
                    .styles(Look.sideways())
                    .styles(Look.grid()))
        .select(
            ":scope svg",
            s ->
                s.block()
                    .mx(CssLength.auto())
                    .maxInlineSize(CssLength.pct(100))
                    .blockSize(CssLength.auto()))
        .select(
            ":scope > button",
            s ->
                s.block()
                    .ms(CssLength.auto())
                    .mt(rem(0.5))
                    .styles(Look.label())
                    .px(rem(0.625))
                    .py(rem(0.3125))
                    .bg(Tokens.SURFACE_CARD)
                    .textColor(Tokens.TEXT_MUTED)
                    .border(Border.hairline(Tokens.BORDER_SUBTLE))
                    .cursor(Cursor.POINTER)
                    .on(State.HOVER, h -> h.textColor(Tokens.TEXT_PRIMARY)))
        .select(":scope:fullscreen", s -> s.bg(Tokens.SURFACE_CANVAS).m(CssLength.zero()))
        .select(
            ":scope:fullscreen > div",
            s -> s.blockSize(CssLength.dvh(100)).p(rem(3)).border(Border.none()))
        .select(
            ":scope:fullscreen > button",
            s -> s.absolute().insetBlockStart(rem(1)).insetInlineEnd(rem(1)).m(CssLength.zero()))
        .select(
            ":scope:fullscreen svg",
            s -> s.inlineSize(CssLength.pct(100)).blockSize(CssLength.pct(100)))
        .select(":scope:fullscreen .enter, :scope:not(:fullscreen) .leave", s -> s.hidden())
        .select(
            ":scope text",
            s -> s.fill(Tokens.TEXT_PRIMARY).fontSize(px(Lettering.SIZE)).fontWeight(520))
        .select(":scope .label", s -> s.fill(Tokens.TEXT_MUTED))
        .select(":scope .caption", s -> s.fill(Tokens.TEXT_MUTED).fontWeight(680))
        .select(":scope .wire", s -> s.stroke(Look.TRACE).strokeWidth(px(2)))
        .select(":scope .dashed", s -> s.strokeDashes(px(6), px(4)))
        .select(":scope .life", s -> s.stroke(Tokens.BORDER_SUBTLE).strokeWidth(px(2)))
        .select(":scope .pad", s -> s.fill(Look.PAD))
        .select(":scope .gap", s -> s.fill(Tokens.SURFACE_CANVAS))
        .select(
            ":scope :is(.body,.ring)",
            s -> s.fill(Look.PACKAGE).stroke(Look.PACKAGE_EDGE).strokeWidth(px(2)))
        .select(
            ":scope .note",
            s -> s.fill(Tokens.SURFACE_SUBTLE).stroke(Look.TRACE).strokeWidth(px(1)))
        .select(
            ":scope .group",
            s -> s.fillNone().stroke(Look.TRACE).strokeWidth(px(1.5)).strokeDashes(px(3), px(5)))
        .select(":scope ol", s -> s.hidden())
        // Pointing at a part lights the wires that reach it.
        .select(":scope .node:hover :is(.body,.ring,.note)", s -> s.stroke(Look.SIGNAL_LINE));
    for (var node = 0; node < TRACED; node++) {
      var edges = ":scope:has([data-node=\"n" + node + "\"]:hover) [data-ends~=\"n" + node + "\"]";
      scope
          .select(edges + " .wire", s -> s.stroke(Look.SIGNAL_LINE))
          .select(edges + " .pad", s -> s.fill(Look.SIGNAL_LINE))
          .select(edges + " .label", s -> s.fill(Tokens.TEXT_PRIMARY));
    }
    // Every diagram has the same rules, so that they are published once.
    for (var step = STEP; step <= COLUMN; step += STEP) {
      var fits = ".fits-" + step;
      scope
          .on(
              FRAME.below(px(step)),
              narrow -> narrow.select(":scope svg.first" + fits, s -> s.hidden()))
          .on(
              FRAME.atLeast(px(step)),
              wide -> wide.select(":scope svg.turned" + fits, s -> s.hidden()));
    }
    scope.on(
        FRAME.below(px(480)),
        narrow ->
            narrow
                .select(":scope .listed, :scope:has(.listed) > button", s -> s.hidden())
                .select(
                    ":scope ol",
                    s -> s.block().ps(rem(1.75)).pe(rem(0.5)).textAlign(TextAlign.START))
                .select(":scope ol li", s -> s.py(rem(0.375)))
                .select(
                    ":scope ol strong",
                    s -> s.block().styles(Look.label()).textColor(Tokens.TEXT_MUTED)));
  }

  @Override
  public DocumentElement expand(DocumentContext context) {
    context.contributeScript(EXPAND);
    // Wider than its column, a drawing scrolls here, where the browser takes the keyboard to it.
    var frame = div();
    // Of two drawings, the first shows while it fits.
    var fits = " fits-" + STEP * (int) Math.ceil(drawings.getFirst().width() * SMALLEST / STEP);
    for (var drawing : drawings) {
      var kind = drawing == drawings.getFirst() ? "first" : "turned";
      frame.child(
          drawing
              .svg()
              .role(Role.IMG)
              .ariaLabel(description)
              .attr(
                  "class", exchanges.isEmpty() ? drawings.size() > 1 ? kind + fits : "" : "listed")
              .minInlineSize(px(drawing.width() * SMALLEST)));
    }
    if (!exchanges.isEmpty()) {
      frame.child(
          ol().children(
                  exchanges.stream()
                      .map(step ->
                          step.between().isEmpty()
                              ? li(step.text())
                              : li(strong(step.between()), text(step.text())))));
    }
    return DocumentElement.of(
        figure(
            frame,
            button(span("Enlarge").attr("class", "enter"), span("Close").attr("class", "leave"))
                .attr("type", "button")
                .attr("data-expand", "")));
  }
}
