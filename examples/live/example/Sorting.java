package example;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.LiveTable;
import dev.nthings.tessera.components.TableColumn;
import dev.nthings.tessera.components.TableColumns;
import dev.nthings.tessera.components.TableGrid;
import dev.nthings.tessera.components.TableOrder;
import dev.nthings.tessera.css.CssLength;
import java.util.List;

public class Sorting {
  record Reading(String service, int millis) {}

  private final List<Reading> readings = List.of(
      new Reading("Stock", 24),
      new Reading("Catalog", 9),
      new Reading("Checkout", 125));
  private final TableColumn<Reading, Integer> latency = TableColumn.of("Latency", Reading::millis)
      .align(TableGrid.Align.NUMERIC)
      .format(ms -> ms + " ms")
      .sortable("latency", Integer::compare);
  private final TableColumns<Reading> columns = TableColumns.of(Reading::service,
      TableColumn.of("Service", Reading::service).rowHeader().sortable("service", String::compareTo),
      latency);
  private TableOrder order = latency.descending();

  private LiveTable view() {
    var table = columns.table("readings", "Request latency", readings, order)
        .stackBelow(CssLength.rem(30));
    return LiveTable.of(table, next -> order = next);
  }

  public BrowserRoot mount(String hostId) {
    return BrowserRoot.mount(hostId, _ -> view());
  }

  public static void main(String[] args) {
    new Sorting().view().intoLiveTree();
  }
}
