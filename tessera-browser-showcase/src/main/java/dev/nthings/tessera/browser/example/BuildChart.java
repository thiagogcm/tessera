package dev.nthings.tessera.browser.example;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.el;
import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.core.Elements.small;
import static dev.nthings.tessera.core.Elements.span;
import static dev.nthings.tessera.core.Elements.strong;
import static dev.nthings.tessera.css.CssColor.srgb;
import static dev.nthings.tessera.css.CssLength.pct;
import static dev.nthings.tessera.css.CssLength.px;
import static dev.nthings.tessera.css.CssLength.zero;

import dev.nthings.tessera.browser.example.BuildRun.Task;
import dev.nthings.tessera.core.AriaCurrent;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.SvgPath;
import dev.nthings.tessera.core.SvgTag;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Animation;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssDuration;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Easing;
import dev.nthings.tessera.css.FontStack;
import dev.nthings.tessera.css.GridTrack;
import dev.nthings.tessera.css.Keyframes;
import dev.nthings.tessera.css.Media;
import dev.nthings.tessera.css.Overflow;
import dev.nthings.tessera.css.ScrollTimeline;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.TimelineAxis;
import dev.nthings.tessera.css.TrackList;
import dev.nthings.tessera.css.Transform;
import dev.nthings.tessera.css.TransformOrigin;
import dev.nthings.tessera.visualization.Interval;
import dev.nthings.tessera.visualization.LinearScale;
import dev.nthings.tessera.visualization.TimeWindow;
import java.util.function.BiFunction;

/// Both renderers use real task links. An HTML node anchors each hint, independent of the SVG's
/// transforms and the graph's scroll position.
final class BuildChart {
  static final CssColor INK = srgb(0x101d26);
  static final CssColor PAPER = srgb(0xf3f5f4);
  static final CssColor MINT = srgb(0x74e5c4);
  static final CssColor GOLD = srgb(0xffc777);
  static final CssColor MUTED = srgb(0xb2c5cf);
  static final CssColor GRID = srgb(0x2b414d);
  private static final int WIDTH = 1000;
  private static final int HEIGHT = 260;
  private static final int RADIUS = 74;
  private static final LinearScale X = new LinearScale(0, WIDTH);
  private static final ScrollTimeline FLOW = ScrollTimeline.named("dependencies");
  private static final Animation PROGRESS =
      Animation.scrollProgress(
              Keyframes.named("build-scroll")
                  .start(s -> s.transform(Transform.scaleX(0)))
                  .end(s -> s.transform(Transform.scaleX(1))),
              FLOW)
          .fill(Animation.Fill.FORWARDS);
  private static final Animation ENTER =
      Animation.of(
          Keyframes.named("build-flow")
              .start(s -> s.strokeDashOffset(30))
              .end(s -> s.strokeDashOffset(0)),
          CssDuration.ms(650),
          Easing.linear());

  final BuildRun run = new BuildRun();

  TagElement panel() {
    return Elements.section()
        .ariaLabel("Build analysis")
        .bg(INK)
        .textColor(PAPER)
        .fontFamily(FontStack.Generic.SYSTEM_UI)
        .tabularNums()
        .maxInlineSize(px(1080))
        .mx(CssLength.auto())
        .rounded(px(20))
        .p(CssLength.min(px(20), CssLength.dvw(4)))
        .child(
            div(
                    div(
                        kicker("WORKFLOW   /   0842"),
                        h1("Release build").my(px(4)).fontSize(px(28))),
                    div(
                        strong("1m 12s").fontSize(px(24)).block(),
                        small("7 tasks · 5 stages").textColor(MUTED)))
                .flex()
                .justifyBetween()
                .itemsCenter()
                .flexWrap()
                .gap(px(8)));
  }

  static TagElement kicker(String text) {
    return small(text)
        .textColor(MINT)
        .fontFamily(FontStack.Generic.MONOSPACE)
        .fontSize(px(12))
        .letterSpacing(px(1));
  }

  CssColor color(String key) {
    return run.slack(key) == 0 ? MINT : GOLD;
  }

  TagElement graph(
      String selected, String highlighted, BiFunction<String, TagElement, IntoElement> bind) {
    var tip =
        el(SvgTag.MARKER)
            .attr("viewBox", "0 0 8 8")
            .attr("refX", "8")
            .attr("refY", "4")
            .attr("markerWidth", "4")
            .attr("markerHeight", "4")
            .attr("orient", "auto")
            .child(
                SvgPath.from(0, 0)
                    .lineTo(8, 4)
                    .lineTo(0, 8)
                    .close()
                    .path()
                    .attr("fill", "context-stroke"));
    var paths =
        el(SvgTag.SVG)
            .ariaHidden(true)
            .attr("viewBox", "0 0 " + WIDTH + " " + HEIGHT)
            .attr("preserveAspectRatio", "none")
            .absolute()
            .inset(zero())
            .inlineSize(pct(100))
            .blockSize(pct(100))
            .child(el(SvgTag.DEFS).child(tip));
    var canvas = div().relative().blockSize(px(HEIGHT)).minInlineSize(px(820)).child(paths);
    for (var task : run.tasks.rows()) {
      for (var key : task.value().needs()) {
        var source = run.row(key);
        double start = WIDTH * run.column(key) + RADIUS;
        double end = WIDTH * run.column(task.key()) - RADIUS - 3;
        // A link skipping a stage takes the free channel below the worker lanes.
        boolean bypass = end - start > WIDTH / 5;
        var to = WIDTH * run.column(task.key());
        var route =
            bypass
                ? SvgPath.from(start, source.value().y())
                    .lineTo(to - 48, source.value().y())
                    .curveTo(
                        to,
                        source.value().y(),
                        to,
                        source.value().y() - 16,
                        to,
                        task.value().y() + 35)
                : SvgPath.horizontal(start, source.value().y(), end, task.value().y());
        var edge = route.path().fillNone().markerEnd(tip.ref());
        boolean critical = run.slack(key) == 0 && run.slack(task.key()) == 0;
        boolean active = highlighted.equals(key) || highlighted.equals(task.key());
        edge.stroke(active ? PAPER : critical ? MINT : srgb(0x8098a6))
            .strokeWidth(px(active ? 3 : 2));
        if (active) {
          edge.strokeDashes(7, 3).animation(ENTER);
        }
        paths.child(edge);
        if (bypass) {
          long wait = task.start() - source.end();
          paths.child(
              el(SvgTag.TEXT)
                  .fill(MUTED)
                  .fontSize(px(14))
                  .attr("dy", "-7")
                  .child(
                      el(SvgTag.TEXT_PATH)
                          .href(edge.ref())
                          .attr("startOffset", "12%")
                          .text(wait + " s spare")));
        }
      }
      var node =
          link(task, selected, highlighted)
              .absolute()
              .insetInlineStart(pct(100 * X.fraction(WIDTH * run.column(task.key()) - RADIUS)))
              .inlineSize(pct(200.0 * RADIUS / WIDTH))
              .insetBlockStart(px(task.value().y() - 32))
              .blockSize(px(64))
              .flex()
              .flexCol()
              .justifyCenter()
              .px(px(12))
              .child(strong(task.value().title()).fontSize(px(15)))
              .child(
                  small(
                      task.duration()
                          + " s · "
                          + (run.slack(task.key()) == 0 ? "critical" : "parallel")))
              .tooltip(t ->
                  t.text(task.value().title() + " · " + task.start() + "–" + task.end() + " s")
                      .p(px(8))
                      .rounded(px(6)));
      canvas.child(bind.apply(task.key(), node));
    }
    return div(
            div(canvas)
                .attr("class", "dependencies")
                .overflowX(Overflow.AUTO)
                .scrollTimeline(FLOW, TimelineAxis.INLINE)
                .role(Role.GROUP)
                .ariaLabel("Build dependencies")
                .tabIndex(0)
                .bg(srgb(0x152731))
                .rounded(px(14)),
            div()
                .ariaHidden(true)
                .bg(MINT)
                .blockSize(px(2))
                .transformOrigin(TransformOrigin.LEFT)
                .transform(Transform.scaleX(0))
                .animation(PROGRESS))
        .timelineScope(FLOW)
        .my(px(12));
  }

  private TagElement link(Interval<Task> task, String selected, String highlighted) {
    var current = task.key().equals(selected);
    var accent = color(task.key());
    var result =
        a(task.value().detail())
            .textDecorationNone()
            .rounded(px(9))
            .border(Border.hairline(current || task.key().equals(highlighted) ? accent : GRID))
            .on(
                State.FOCUS_VISIBLE,
                s -> s.outline(Border.solid(px(2), PAPER)).outlineOffset(px(2)));
    if (current) {
      result.ariaCurrent(AriaCurrent.TRUE).bg(accent).textColor(INK);
    } else {
      result.bg(task.key().equals(highlighted) ? srgb(0x324856) : INK).textColor(PAPER);
    }
    return result;
  }

  TagElement rows(
      TimeWindow window,
      String selected,
      String highlighted,
      int divisions,
      boolean critical,
      BiFunction<String, TagElement, IntoElement> bind) {
    var cols = TrackList.of(px(92), GridTrack.minmax(zero(), GridTrack.fr(1)), px(38));
    var ticks = span().relative().textColor(MUTED);
    for (var tick : window.ticks(divisions, n -> n + "s")) {
      double shift = tick.position() == 0 ? 0 : tick.position() == 1 ? -100 : -50;
      ticks.child(
          span(tick.label())
              .absolute()
              .transform(Transform.translateX(pct(shift)))
              .live(s -> s.insetInlineStart(pct(100 * tick.position()))));
    }
    var scale =
        small(span("Task"), ticks, span("Time").justifySelfEnd())
            .ariaHidden(true)
            .grid()
            .gridColumns(cols)
            .gap(px(8))
            .px(px(11))
            .textColor(MUTED)
            .my(px(6));
    var rows = div().role(Role.LIST).ariaLabel("Task durations").grid().gap(px(3));
    for (var task : run.tasks.rows()) {
      if (critical && run.slack(task.key()) != 0) {
        continue;
      }
      var lane =
          span()
              .bg(task.key().equals(selected) ? srgb(0xffffff, .58) : GRID)
              .block()
              .blockSize(px(10))
              .rounded(px(4))
              .ariaHidden(true);
      var color = color(task.key());
      window
          .clip(task)
          .ifPresent(mark ->
              lane.child(
                  span()
                      .block()
                      .rounded(px(4))
                      .blockSize(px(10))
                      .bg(task.key().equals(selected) ? INK : color)
                      .on(Media.FORCED_COLORS, s -> s.borderBlockStart(Border.solid(px(4), color)))
                      .live(s ->
                          s.ms(pct(mark.offset() * 100)).inlineSize(pct(mark.length() * 100)))));
      var item =
          link(task, selected, highlighted)
              .grid()
              .itemsCenter()
              .gridColumns(cols)
              .gap(px(8))
              .px(px(10))
              .py(px(6))
              .fontSize(px(14))
              .children(
                  span(task.value().title()), lane, strong(task.duration() + "s").justifySelfEnd());
      rows.child(div(bind.apply(task.key(), item)).role(Role.LISTITEM).key(task.key()));
    }
    return div(scale, rows);
  }

  TagElement detail(Interval<Task> row) {
    var task = row.value();
    long slack = run.slack(row.key());
    var detail =
        div(
                strong(task.title() + " · " + row.start() + "–" + row.end() + " s")
                    .textColor(color(row.key())),
                span(slack == 0 ? "On the critical path" : slack + " s of slack"))
            .flex()
            .itemsCenter()
            .flexWrap()
            .gap(px(12))
            .bg(GRID)
            .p(px(14))
            .rounded(px(10))
            .my(px(12));
    for (var key : task.needs()) {
      var parent = run.row(key).value();
      detail.child(a(parent.detail(), "← " + parent.title()).textColor(PAPER));
    }
    return detail;
  }
}
