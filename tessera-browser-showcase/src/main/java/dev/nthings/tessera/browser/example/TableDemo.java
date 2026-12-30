package dev.nthings.tessera.browser.example;

import static dev.nthings.tessera.components.TableGrid.Align.NUMERIC;
import static dev.nthings.tessera.core.Elements.details;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.core.Elements.summary;
import static dev.nthings.tessera.css.CssLength.rem;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.LiveTable;
import dev.nthings.tessera.components.DataTable;
import dev.nthings.tessera.components.TableColumn;
import dev.nthings.tessera.components.TableColumns;
import dev.nthings.tessera.components.TableOrder;
import dev.nthings.tessera.css.TableLayout;
import java.util.List;

/// The static report and its interactive counterpart share columns, values and initial order.
/// Sorting a row moves its native disclosure with it.
final class TableDemo {
  private record Reading(String service, int millis, String region) {}

  private static final List<Reading> READINGS =
      List.of(
          new Reading("Stock", 24, "Frankfurt"),
          new Reading("Catalog", 9, "London"),
          new Reading("Checkout", 125, "Paris"),
          new Reading("Payment", 24, "Lisbon"));
  private static final TableColumn<Reading, Integer> LATENCY =
      TableColumn.of("Latency", Reading::millis)
          .width(rem(10))
          .align(NUMERIC)
          .format(ms -> ms + " ms")
          .styles((ms, cell) -> cell.fontWeight(ms >= 100 ? 700 : 400))
          .sortable("latency", Integer::compare);
  private static final TableColumns<Reading> COLUMNS =
      TableColumns.of(
          Reading::service,
          TableColumn.of("Service", Reading::service)
              .rowHeader()
              .sortable("service", String::compareTo),
          LATENCY,
          TableColumn.of("Location", Reading::region)
              .render(region -> details(summary("Region"), p(region))));

  private TableOrder order = LATENCY.descending();

  static BrowserRoot mount(String host) {
    var page = new TableDemo();
    return BrowserRoot.mount(
        host, _ -> LiveTable.of(report(page.order), next -> page.order = next));
  }

  static DataTable fallback() {
    return report(LATENCY.descending());
  }

  private static DataTable report(TableOrder order) {
    return COLUMNS
        .table("readings", "Request latency", READINGS, order)
        .tableLayout(TableLayout.FIXED)
        .stackBelow(rem(36));
  }
}
