package example;

import module java.base;
import module dev.nthings.tessera.compiler;

import static dev.nthings.tessera.components.TableGrid.body;
import static dev.nthings.tessera.components.TableGrid.columnHeader;
import static dev.nthings.tessera.components.TableGrid.data;
import static dev.nthings.tessera.components.TableGrid.head;
import static dev.nthings.tessera.components.TableGrid.row;
import static dev.nthings.tessera.components.TableGrid.rowHeader;

import dev.nthings.tessera.visualization.TimeSeries.Sample;

public class Samples {
  public static void main(String[] args) {
    var reports =
        new TimeSeries<>(new TimeWindow(1, 3), List.of(new Sample<>(1, 4), new Sample<>(3, 0)));
    var rows = new ArrayList<TableGrid.Row>();
    for (long time = reports.window().start(); time <= reports.window().end(); time++) {
      String count = reports.at(time).map(s -> s.value().toString()).orElse("No report");
      rows.add(row(rowHeader(time + " s"), data(count)));
    }
    var readings =
        DataTable.of(
            "Requests by second",
            TableGrid.of(
                head(row(columnHeader("Second"), columnHeader("Requests"))),
                body(rows.toArray(TableGrid.Row[]::new))));
    var page = Compiler.forPage().compile(PageDocument.of("Requests", Elements.main(readings)));
    assert page.html().contains("No report");
    assert page.html().contains(">0</td>");
  }
}
