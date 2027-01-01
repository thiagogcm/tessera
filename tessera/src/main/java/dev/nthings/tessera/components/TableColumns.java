package dev.nthings.tessera.components;

import dev.nthings.tessera.components.TableGrid.Row;
import dev.nthings.tessera.components.TableGrid.Section;
import dev.nthings.tessera.components.TableGrid.SectionKind;
import dev.nthings.tessera.css.CssLength;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/// Reusable typed columns for a flat [DataTable]. A row key keeps controls and headers attached to
/// the same item across filters and sorts. For mixed row groups or merged cells use [TableGrid].
///
/// ```java
/// var service = TableColumn.of("Service", Reading::name).rowHeader();
/// var latency = TableColumn.of("P99", Reading::millis)
///     .format(ms -> ms + " ms").sortable("latency", Integer::compare);
/// var columns = TableColumns.of(Reading::name, service, latency);
/// var table = columns.table("services", "Service health", readings, latency.descending());
/// ```
public final class TableColumns<R> {
  private final Function<R, String> key;
  private final List<TableColumn<R, ?>> columns;

  private TableColumns(Function<R, String> key, List<TableColumn<R, ?>> columns) {
    this.key = Objects.requireNonNull(key);
    this.columns = List.copyOf(columns);
  }

  /// Retains the column definitions in display order. Give each row a stable, distinct key.
  @SafeVarargs
  public static <R> TableColumns<R> of(
      Function<R, String> key, TableColumn<R, ?> first, TableColumn<R, ?>... more) {
    var columns = new ArrayList<TableColumn<R, ?>>(more.length + 1);
    columns.add(first);
    for (var column : more) {
      columns.add(column);
    }
    return new TableColumns<>(key, columns);
  }

  /// Renders the rows in encounter order. An empty result retains the column headers.
  public DataTable table(String scopeId, String caption, Iterable<? extends R> rows) {
    return table(scopeId, caption, rows, null);
  }

  /// Renders a snapshot in the requested order, or encounter order if `order` is null. The input
  /// stays untouched. Equal values keep their encounter order and missing values come last.
  /// [DataTable#sortHeaders] can supply links or live controls to change the order.
  public DataTable table(
      String scopeId, String caption, Iterable<? extends R> rows, @Nullable TableOrder order) {
    var headings = new ArrayList<TableGrid.Entry>(columns.size());
    var widths = new CssLength[columns.size()];
    var sized = false;
    var sortKeys = new LinkedHashMap<Integer, String>();
    TableColumn<R, ?> sorted = null;
    for (var i = 0; i < columns.size(); i++) {
      var column = columns.get(i);
      headings.add(column.heading());
      var width = column.width();
      sized |= width != null;
      widths[i] = width == null ? CssLength.auto() : width;
      var sortKey = column.sortKey();
      if (sortKey != null) {
        if (sortKeys.containsValue(sortKey)) {
          throw new IllegalArgumentException("Duplicate table sort key: " + sortKey);
        }
        sortKeys.put(i, sortKey);
        if (order != null && order.key().equals(sortKey)) {
          sorted = column;
        }
      }
    }
    List<Row> body;
    if (order == null) {
      body = new ArrayList<>();
      for (var item : rows) {
        body.add(row(item, null, null));
      }
    } else {
      if (sorted == null) {
        throw new IllegalArgumentException("Unknown table sort key: " + order.key());
      }
      var by = sorted;
      body = by.sorted(rows, order.descending(), (item, cell) -> row(item, by, cell));
    }
    var head = TableGrid.head(new Row(headings, null));
    var grid =
        body.isEmpty()
            ? TableGrid.of(head)
            : TableGrid.of(head, new Section(SectionKind.BODY, body));
    var table = new DataTable(caption, grid, sortKeys, order).scopeId(scopeId);
    return sized ? table.columnWidths(widths) : table;
  }

  private Row row(R item, @Nullable TableColumn<R, ?> sorted, TableGrid.@Nullable Cell reading) {
    var cells = new ArrayList<TableGrid.Entry>(columns.size());
    for (var column : columns) {
      cells.add(column == sorted ? Objects.requireNonNull(reading) : column.cell(item));
    }
    return new Row(cells, Objects.requireNonNull(key.apply(item)));
  }
}
