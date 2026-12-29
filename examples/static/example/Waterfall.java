package example;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.css.CssLength.pct;
import static dev.nthings.tessera.css.CssLength.px;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.visualization.Interval;
import dev.nthings.tessera.visualization.IntervalSeries;
import dev.nthings.tessera.visualization.TimeWindow;
import java.util.List;

public class Waterfall {
  public static void main(String[] args) {
    var tasks =
        new IntervalSeries<>(
            List.of(
                new Interval<>("build", 0, 4, "Compile"),
                new Interval<>("unit", 4, 10, "Unit tests"),
                new Interval<>("lint", 4, 7, "Lint")));
    var window = new TimeWindow(0, 10);
    var body = dev.nthings.tessera.core.Elements.main(h1("Build"));
    var axis = div().flex().justifyBetween();
    for (var tick : window.ticks(2, seconds -> seconds + " s")) {
      axis.child(dev.nthings.tessera.core.Elements.small(tick.label()));
    }
    body.child(axis);
    for (var task : tasks.rows()) {
      var lane = div(task.value() + " · " + task.duration() + " s");
      window
          .clip(task)
          .ifPresent(mark ->
              lane.child(
                  div()
                      .ms(pct(mark.offset() * 100))
                      .inlineSize(pct(mark.length() * 100))
                      .blockSize(px(8))
                      .bg(CssColor.srgb(0x028477))));
      body.child(lane.key(task.key()));
    }
    var page = Compiler.forPage().compile(PageDocument.of("Build", body));
    assert page.html().contains("Unit tests · 6 s");
    assert page.css().contains("inline-size:60%");
  }
}
