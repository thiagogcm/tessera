package example;

import static dev.nthings.tessera.components.TableGrid.body;
import static dev.nthings.tessera.components.TableGrid.columnHeader;
import static dev.nthings.tessera.components.TableGrid.data;
import static dev.nthings.tessera.components.TableGrid.head;
import static dev.nthings.tessera.components.TableGrid.row;
import static dev.nthings.tessera.components.TableGrid.rowHeader;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.components.DataTable;
import dev.nthings.tessera.components.TableGrid;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.visualization.TimeSeries;
import dev.nthings.tessera.visualization.TimeSeries.Sample;
import dev.nthings.tessera.visualization.TimeWindow;
import java.util.ArrayList;
import java.util.List;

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
