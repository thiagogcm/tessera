package example;

import static dev.nthings.tessera.core.Elements.*;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.visualization.TimeSeries;
import dev.nthings.tessera.visualization.TimeSeries.Sample;
import dev.nthings.tessera.visualization.TimeWindow;
import java.util.List;

public class Samples {
  public static void main(String[] args) {
    var reports =
        new TimeSeries<>(new TimeWindow(1, 3), List.of(new Sample<>(1, 4), new Sample<>(3, 0)));
    var rows = tbody();
    for (long time = reports.window().start(); time <= reports.window().end(); time++) {
      String count = reports.at(time).map(s -> s.value().toString()).orElse("No report");
      rows.child(tr(th(time + " s").attr("scope", "row"), td(count)));
    }
    var readings =
        table(
            caption("Requests by second"),
            thead(tr(th("Second").attr("scope", "col"), th("Requests").attr("scope", "col"))),
            rows);
    var page = Compiler.forPage().compile(PageDocument.of("Requests", Elements.main(readings)));
    assert page.html().contains("No report");
    assert page.html().contains(">0</td>");
  }
}
