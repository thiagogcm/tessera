package dev.nthings.tessera.browser.example;

import static dev.nthings.tessera.components.TableGrid.Align.NUMERIC;
import static dev.nthings.tessera.core.Elements.details;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.core.Elements.summary;
import static dev.nthings.tessera.css.CssLength.rem;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.browser.LiveTable;
import dev.nthings.tessera.browser.SharedView;
import dev.nthings.tessera.components.TableColumn;
import dev.nthings.tessera.components.TableColumns;
import dev.nthings.tessera.components.TableOrder;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.css.TableLayout;
import dev.nthings.tessera.document.Documents;
import java.util.List;
import java.util.Locale;

/// The static report and its interactive counterpart share columns, values and initial order.
/// Sorting a row moves its native disclosure with it.
final class TableDemo implements SharedView {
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

  private String query = "";
  private int delay;

  static BrowserRoot mount(String host) {
    return BrowserRoot.mount(host, new TableDemo().explorer().live());
  }

  SharedView explorer() {
    return controls -> {
      var field = ElementRef.scoped("query");
      var run = ElementRef.scoped("run");
      return Elements.section(
          controls.bind(
              () -> Documents.wasmStart("Search services").id(field),
              _ ->
                  LiveElement.of(
                          Elements.input(InputType.SEARCH).id(field).ariaLabel("Search services"))
                      .bindValue(query)
                      .onValueChange(text -> query = text)),
          controls.bind(
              () -> Documents.wasmStart("Run").id(run),
              root ->
                  LiveElement.of(Elements.button("Clear filter").id(run))
                      .onClick(root.update(() -> query = ""))),
          controls.button(Elements.button("Refresh readings"), () -> delay++),
          render(controls));
    };
  }

  @Override
  public IntoElement render(Controls controls) {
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
    return controls.bind(() -> report, _ -> LiveTable.of(report, next -> order = next));
  }
}
