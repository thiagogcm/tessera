package example;

import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.css.CssColor.srgb;
import static dev.nthings.tessera.css.CssLength.px;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.visualization.Interval;
import dev.nthings.tessera.visualization.LinearScale;
import dev.nthings.tessera.visualization.SeriesMetric;
import dev.nthings.tessera.visualization.SeriesPlot;
import dev.nthings.tessera.visualization.TimeSeries;
import dev.nthings.tessera.visualization.TimeSeries.Sample;
import dev.nthings.tessera.visualization.TimeWindow;
import java.util.List;

public class Comparison {
  record Note(String label, String source) {}

  public static void main(String[] args) {
    var history = new TimeSeries<>(new TimeWindow(0, 7), List.of(
        new Sample<>(0, 85), new Sample<>(1, 110), new Sample<>(3, 90),
        new Sample<>(4, 94), new Sample<>(5, 140), new Sample<>(6, 155), new Sample<>(7, 96)));
    var current = history.slice(new TimeWindow(4, 7));
    var previous = history.previous(current.window());
    var rate = new SeriesMetric<Integer>("Traffic", srgb(0x086957), n -> n, n -> (int) n + " req/s");
    var prior = new SeriesMetric<Integer>("Previous", srgb(0x6347ae), rate.value(), rate.format());
    var plot = new SeriesPlot<>(current, new LinearScale(0, 180), 600, 160);
    var chart = plot.chart("Checkout traffic", srgb(0xdce3ee),
        current.window().ticks(3, t -> t + " s"), plot.scale().ticks(3, n -> (int) n + ""));
    var body = Elements.main(h1("Checkout traffic"));
    var notes = List.of(
        new Interval<>("burst", 5, 6, new Note("High traffic", "Rate monitor")),
        new Interval<>("release", 5, 5, new Note("Rollout", "Deployment log")));
    for (var note : notes) {
      plot.annotation(note).ifPresent(mark -> {
        boolean point = note.duration() == 0;
        chart.layer(point ? mark.stroke(srgb(0x8a4900)).strokeWidth(px(2))
                          : mark.fill(srgb(0xffedce)));
        String time = point ? note.start() + " s" : note.start() + "–" + note.end() + " s";
        body.child(p(time + " · " + note.value().label() + " · " + note.value().source()));
      });
    }

    chart.line(rate);
    previous.ifPresent(data -> chart.compare(data, prior));
    var active = current.at(5);
    body.child(chart.legend(active)).child(chart.layout(active));
    var baseline = previous.map(data -> data.alignTo(current.window()));
    for (var sample : current.samples()) {
      String delta = baseline.flatMap(data -> data.at(sample.time()))
          .map(before -> (sample.value() - before.value()) + " req/s")
          .orElse("unknown");
      body.child(p(sample.time() + " s · " + sample.value() + " req/s · change " + delta));
    }
    var html = Compiler.forPage().compile(PageDocument.of("Checkout traffic", body)).html();
    assert html.contains("5 s · 140 req/s · change 30 req/s");
    assert html.contains("6 s · 155 req/s · change unknown");
    assert html.contains("5 s · Rollout · Deployment log");
  }
}
