package example;

import static dev.nthings.tessera.components.TableGrid.Align.NUMERIC;
import static dev.nthings.tessera.css.CssLength.rem;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.components.TableColumn;
import dev.nthings.tessera.components.TableColumns;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.css.TableLayout;
import dev.nthings.tessera.page.PageDocument;
import java.util.List;

public class Columns {
  record Reading(String name, int millis) {}

  public static void main(String[] args) {
    var readings = List.of(new Reading("Catalog", 9), new Reading("Checkout", 100));
    var name = TableColumn.of("Service", Reading::name).rowHeader();
    var latency = TableColumn.of("Latency", Reading::millis)
        .width(rem(10)).align(NUMERIC)
        .format(ms -> ms + " ms")
        .styles((ms, cell) -> cell.fontWeight(ms >= 100 ? 700 : 400))
        .sortable("latency", Integer::compare);
    var report = TableColumns.of(Reading::name, name, latency)
        .table("services", "Request latency", readings, latency.descending())
        .tableLayout(TableLayout.FIXED)
        .stackBelow(rem(30));

    var page = Compiler.forPage().compile(PageDocument.of("Services", Elements.main(report)));
    assert page.html().indexOf("100 ms") < page.html().indexOf("9 ms");
  }
}
