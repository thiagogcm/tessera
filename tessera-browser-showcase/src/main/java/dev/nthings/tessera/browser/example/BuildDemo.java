package dev.nthings.tessera.browser.example;

import static dev.nthings.tessera.browser.example.BuildChart.GOLD;
import static dev.nthings.tessera.browser.example.BuildChart.GRID;
import static dev.nthings.tessera.browser.example.BuildChart.INK;
import static dev.nthings.tessera.browser.example.BuildChart.MINT;
import static dev.nthings.tessera.browser.example.BuildChart.MUTED;
import static dev.nthings.tessera.browser.example.BuildChart.PAPER;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.small;
import static dev.nthings.tessera.css.CssLength.pct;
import static dev.nthings.tessera.css.CssLength.px;
import static dev.nthings.tessera.css.CssLength.zero;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.BrowserServices;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveContext;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.browser.TimeBrush;
import dev.nthings.tessera.browser.TimeSlider;
import dev.nthings.tessera.browser.example.BuildRun.Task;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.SvgTag;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.Cursor;
import dev.nthings.tessera.css.Media;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.TouchAction;
import dev.nthings.tessera.visualization.IntervalPlot;
import dev.nthings.tessera.visualization.LinkedSelection;
import dev.nthings.tessera.visualization.TimeViewport;
import java.util.function.BiFunction;

/// All three views use the same application keys. Only deliberate navigation changes the URL.
final class BuildDemo {
  private final BuildChart chart = new BuildChart();
  private final BuildRun run = chart.run;
  private final LinkedSelection<String> selection = new LinkedSelection<>("image");
  private TimeViewport view = TimeViewport.full(run.full);
  private boolean critical;
  private int divisions = 4;

  private final IntervalPlot<Task> plot = new IntervalPlot<>(run.tasks, run.full, 1000, 10);
  private final ElementRef ruler = ElementRef.scoped("overview");
  private final TimeBrush brush =
      TimeBrush.svg(
          ruler,
          plot.width(),
          ElementRef.scoped("brush"),
          (services, point) ->
              plot.pick(point.x(), point.y())
                  .ifPresent(row -> services.goToFragment(row.value().detail())));

  static IntoElement fallback() {
    var chart = new BuildChart();
    var panel =
        chart
            .panel()
            .child(chart.graph("", "", (_, link) -> link))
            .child(chart.rows(chart.run.full, "", "", 3, false, (_, link) -> link));
    for (var row : chart.run.tasks.rows()) {
      panel.child(
          chart
              .detail(row)
              .id(row.value().detail())
              .on(State.TARGET, s -> s.outline(Border.solid(px(2), MINT))));
    }
    return panel;
  }

  static BrowserRoot mount(String host) {
    return BrowserRoot.mount(host, new BuildDemo()::view);
  }

  private void restore(BrowserServices services) {
    selection.select(
        run.tasks.rows().stream()
            .filter(row -> services.fragmentTarget(row.value().detail()))
            .map(row -> row.key())
            .findFirst()
            .orElse("image"));
  }

  private LiveContent view(LiveContext context) {
    var root = context.root();
    var selected = selection.selected();
    var active = selection.highlighted();
    var pinned = run.row(selected);
    var inspector = Elements.aside().ariaLabel("Task details");
    for (var row : run.tasks.rows()) {
      inspector.child(Elements.span().id(row.value().detail()));
    }
    inspector.child(chart.detail(pinned).role(Role.STATUS));
    if (critical && run.slack(selected) > 0 || view.window().clip(pinned).isEmpty()) {
      inspector.child(small("Outside the visible tasks").textColor(GOLD));
    }
    return LiveElement.of(chart.panel())
        .child(
            Live.compose(at -> {
              BiFunction<String, TagElement, IntoElement> bind =
                  (key, link) -> at.place(LiveElement.of(link).highlight(root, selection, key));
              return Elements.fragment(
                  chart.graph(selected, active, bind),
                  inspector,
                  at.place(controls(root)),
                  at.place(overview(root)),
                  chart.rows(view.window(), selected, active, divisions, critical, bind));
            }))
        .child(
            Live.effect(
                "navigation",
                services -> {
                  services.onFragmentChange(() -> restore(services));
                  root.update(() -> restore(services)).run();
                  services.observeSize(ruler, bounds -> divisions = bounds.width() < 560 ? 2 : 6);
                }));
  }

  private LiveContent overview(BrowserRoot root) {
    var window = view.window();
    var svg =
        plot.svg("Build overview")
            .id(ruler)
            .tabIndex(0)
            .touchAction(TouchAction.PAN_Y_PINCH_ZOOM)
            .cursor(Cursor.GRAB)
            .block()
            .inlineSize(pct(100))
            .blockSize(px(plot.height()))
            .on(State.FOCUS_VISIBLE, s -> s.outline(Border.solid(px(2), PAPER)));
    svg.child(
        Elements.el(SvgTag.RECT)
            .attr("x", Double.toString(run.full.fraction(window.start()) * plot.width()))
            .attr("width", Double.toString(run.full.fraction(window.duration()) * plot.width()))
            .attr("height", "100%")
            .fill(GRID));
    for (var bar : plot.bars()) {
      var key = bar.row().key();
      var rect = bar.rect().attr("rx", "3").fill(chart.color(key));
      if (key.equals(selection.selected())) {
        rect.stroke(PAPER).strokeWidth(px(1.5));
      } else if (!key.equals(selection.highlighted())) {
        rect.opacity(.65);
      }
      svg.child(rect);
    }
    return LiveElement.of(div().relative().my(px(10)))
        .child(brush.bind(root, LiveElement.of(svg), view, next -> view = next))
        .child(brush.overlay().bg(PAPER).opacity(.32));
  }

  private LiveContent controls(BrowserRoot root) {
    var pinned = run.row(selection.selected());
    return LiveElement.of(div().grid().gap(px(10)))
        .child(
            LiveElement.of(div().flex().flexWrap().itemsCenter().gap(px(8)))
                .child(
                    BuildChart.kicker(
                            "TIMELINE   /   "
                                + view.window().start()
                                + "–"
                                + view.window().end()
                                + " s")
                        .me(px(6)))
                .child(
                    action(
                        "Zoom to task",
                        root.update(() -> {
                          critical = false;
                          view = view.brush(pinned.start(), pinned.end());
                        })))
                .child(action("Reset range", root.update(() -> view = view.reset())))
                .child(
                    LiveElement.of(
                            button("Critical path")
                                .ariaPressed(critical)
                                .on(State.PRESSED, s -> s.bg(MINT).textColor(INK)))
                        .onClick(
                            root.update(() -> {
                              selection.clearPreview();
                              critical = !critical;
                            }))))
        .child(
            LiveElement.of(div().flex().gap(px(12)))
                .child(endpoint("Start", TimeSlider.START))
                .child(endpoint("End", TimeSlider.END)))
        .child(
            small(
                    "Drag across the full build or tap a bar. Use + and − to zoom, arrows to pan and Home to reset.")
                .textColor(MUTED));
  }

  private LiveElement endpoint(String label, TimeSlider end) {
    var field =
        Elements.input(InputType.RANGE)
            .accentColor(MINT)
            .inlineSize(pct(100))
            .minInlineSize(zero());
    return LiveElement.of(
            Elements.label(label)
                .textColor(MUTED)
                .minInlineSize(zero())
                .flexGrow(1)
                .fontSize(px(13)))
        .child(end.bind(field, view, n -> n + " s", next -> view = next));
  }

  private static TagElement button(String label) {
    return Elements.button(label)
        .attr("type", "button")
        .fontInherit()
        .fontSize(px(14))
        .border(Border.hairline(MUTED))
        .textColor(PAPER)
        .bg(INK)
        .cursor(Cursor.POINTER)
        .rounded(px(7))
        .px(px(12))
        .py(px(6))
        .on(State.HOVER, s -> s.bg(GRID))
        .on(Media.FORCED_COLORS, s -> s.underline());
  }

  private static LiveElement action(String label, Runnable act) {
    return LiveElement.of(button(label)).onClick(act);
  }
}
