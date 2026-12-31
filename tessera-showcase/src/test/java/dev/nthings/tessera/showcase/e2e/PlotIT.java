package dev.nthings.tessera.showcase.e2e;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.px;
import static org.assertj.core.api.Assertions.assertThat;

import com.microsoft.playwright.Page;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.visualization.Interval;
import dev.nthings.tessera.visualization.LinearScale;
import dev.nthings.tessera.visualization.PlotFrame;
import dev.nthings.tessera.visualization.RollingSeries;
import dev.nthings.tessera.visualization.SeriesPlot;
import dev.nthings.tessera.visualization.TimeWindow;
import java.util.List;
import org.junit.jupiter.api.DisplayName;

@DisplayName("Plots")
class PlotIT {
  @BrowserTest
  @DisplayName("lines, steps, areas and bands leave the same gap where a report is missing")
  void linesStepsAreasAndBandsLeaveTheSameGap(Session session) {
    var reports = new RollingSeries<Integer>(5, 10, Math::max);
    reports.add(0, 1);
    reports.add(10, 3);
    reports.add(20, 2);
    reports.add(40, 1);
    var plot = new SeriesPlot<>(reports.snapshot(40), new LinearScale(0, 4), 100, 40);
    var ink = CssColor.srgb(0x124559);
    var chart =
        plot.svg("Request latency")
            .inlineSize(px(100))
            .blockSize(px(40))
            .children(
                plot.line(n -> n).attr("class", "trend").stroke(ink),
                plot.step(n -> n).attr("class", "held").stroke(ink),
                plot.area(n -> n, 0).attr("class", "area").fill(ink),
                plot.band(n -> n - 1, n -> n).attr("class", "spread").fill(ink));
    var page = session.page();
    page.setContent(Compiler.forPage().compile(PageDocument.of("Latency", main(chart))).html());
    // Halfway between the first two reports the line interpolates but the step holds.
    assertThat(hits(page, "trend", 12.5, 20)).isTrue();
    assertThat(hits(page, "held", 12.5, 30)).isTrue();
    assertThat(hits(page, "held", 12.5, 20)).isFalse();
    assertThat(hits(page, "area", 37.5, 32)).isTrue();
    assertThat(hits(page, "spread", 37.5, 20)).isTrue();
    assertThat(hits(page, "spread", 37.5, 32)).isFalse();
    // No layer may interpolate across the missing 30-second report.
    assertThat(hits(page, "trend", 75, 25)).isFalse();
    assertThat(hits(page, "held", 75, 20)).isFalse();
    assertThat(hits(page, "area", 75, 35)).isFalse();
    assertThat(hits(page, "spread", 75, 30)).isFalse();
  }

  private static boolean hits(Page page, String layer, double x, double y) {
    return (boolean)
        page.locator("." + layer)
            .evaluate(
                """
                (path,[x,y]) => {
                  const p=new DOMPoint(x,y), style=getComputedStyle(path);
                  return (style.fill !== 'none' && path.isPointInFill(p))
                      || (style.stroke !== 'none' && path.isPointInStroke(p));
                }
                """,
                List.of(x, y));
  }

  @BrowserTest
  @DisplayName("stacked panels share their time edges however long the labels are")
  void linkedPanelsKeepTheSameTimeEdgesWithLargeLocalizedLabels(Session session) {
    var time = new TimeWindow(8, 14).ticks(6, h -> h + " heures UTC");
    var scale = new LinearScale(0, 20);
    var shortAxis = new PlotFrame(640, 80, time, scale.ticks(1, v -> (int) v + " s"));
    var longAxis = new PlotFrame(640, 80, time, scale.ticks(1, v -> (int) v + " kbit/s"));
    var grid = CssColor.srgb(0x667788);
    var stack =
        PlotFrame.stack(
            PlotFrame.panel(h2("Durée"), shortAxis.layout(shortAxis.svg("Durée", grid))),
            PlotFrame.panel(h2("Débit"), longAxis.layout(longAxis.svg("Débit", grid))));
    var page = session.page();
    page.setContent(Compiler.forPage().compile(PageDocument.of("Réseau", main(stack))).html());
    var first = page.locator("svg").first();
    var second = page.locator("svg").last();
    for (String dir : List.of("ltr", "rtl")) {
      page.locator("main").evaluate("(e,dir) => e.dir=dir", dir);
      for (int width : List.of(280, 1280)) {
        page.locator("main")
            .evaluate("(e,w) => {e.style.width=w+'px';e.style.fontSize='20px'}", width);
        var duration = first.boundingBox();
        var volume = second.boundingBox();
        assertThat(Math.abs(duration.x - volume.x)).isLessThan(1);
        assertThat(Math.abs(duration.width - volume.width)).isLessThan(1);
        var start = page.getByText("8 heures UTC").first().boundingBox();
        var end = page.getByText("14 heures UTC").first().boundingBox();
        assertThat(start.width).isPositive();
        assertThat(end.width).isPositive();
        assertThat(start.x + start.width).isLessThan(end.x);
        assertThat(Math.abs(start.x - duration.x)).isLessThan(1);
        assertThat(Math.abs(end.x + end.width - duration.x - duration.width)).isLessThan(1);
      }
    }
  }

  @BrowserTest
  @DisplayName("labels and a marker at the end fit a narrow timeline in both directions")
  void longUnitLabelsAndEndMarkersFitANarrowTimeline(Session session) {
    var window = new TimeWindow(1000, 1100);
    var task = new Interval<>("done", 1100, 1100, "Done");
    var body = main();
    for (String dir : List.of("ltr", "rtl")) {
      var axis = PlotFrame.labels(window.ticks(2, time -> time + " ms"));
      var end = window.clip(task).orElseThrow().bar().blockSize(px(6));
      body.child(div(axis, end).attr("dir", dir).inlineSize(px(280)));
    }
    var page = session.page();
    page.setContent(Compiler.forPage().compile(PageDocument.of("Elapsed", body)).html());
    for (String dir : List.of("ltr", "rtl")) {
      var timeline = page.locator("main > div[dir=" + dir + "]");
      var start = timeline.getByText("1000 ms").boundingBox();
      var end = timeline.getByText("1100 ms").boundingBox();
      var mark = timeline.locator(":scope > :last-child").boundingBox();
      assertThat(end.y + end.height).isLessThanOrEqualTo(mark.y + .5);
      assertThat(Math.abs(start.y - end.y)).isLessThan(1);
      assertThat(mark.width).isGreaterThanOrEqualTo(1);
      assertThat(Math.abs(end.x + end.width - mark.x - mark.width)).isLessThan(1);
    }
  }
}
