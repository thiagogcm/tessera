package dev.nthings.tessera.browser.example;

import static dev.nthings.tessera.components.TableGrid.Align.NUMERIC;
import static dev.nthings.tessera.core.Elements.details;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.core.Elements.summary;
import static dev.nthings.tessera.css.CssLength.rem;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.browser.LiveTable;
import dev.nthings.tessera.components.TableColumn;
import dev.nthings.tessera.components.TableColumns;
import dev.nthings.tessera.components.TableOrder;
import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.css.TableLayout;
import dev.nthings.tessera.document.Documents;
import java.util.List;
import java.util.Locale;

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

  private static final ElementRef SEARCH = ElementRef.scoped("query");
  private static final ElementRef RUN = ElementRef.scoped("run");

  private TableOrder order = LATENCY.descending();

  private String query = "";
  private int delay;

  static BrowserRoot mount(String host) {
    var demo = new TableDemo();
    return BrowserRoot.mount(host, _ -> demo.explorer());
  }

  Content explorer() {
    return Elements.section(
        Live.when(
            () -> Documents.wasmStart("Search services").id(SEARCH),
            _ ->
                Elements.input(InputType.SEARCH)
                    .id(SEARCH)
                    .ariaLabel("Search services")
                    .bindValue(query, text -> query = text)),
        Live.when(
            () -> Documents.wasmStart("Run").id(RUN),
            _ -> Elements.button("Clear filter").id(RUN).onClick(() -> query = "")),
        Elements.button("Refresh readings").onClick(() -> delay++),
        report());
  }

  Content report() {
    var rows =
        READINGS.stream()
            .filter(row ->
                row.service().toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT)))
            .map(row -> new Reading(row.service(), row.millis() + delay, row.region()))
            .toList();
    var report =
        COLUMNS
            .table("readings", "Request latency", rows, order)
            .tableLayout(TableLayout.FIXED)
            .stackBelow(rem(36));
    return LiveTable.of(report, next -> order = next);
  }
}
