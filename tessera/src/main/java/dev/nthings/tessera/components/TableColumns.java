package dev.nthings.tessera.components;

import dev.nthings.tessera.components.TableGrid.Cell;
import dev.nthings.tessera.components.TableGrid.Row;
import dev.nthings.tessera.components.TableGrid.Section;
import dev.nthings.tessera.components.TableGrid.SectionKind;
import dev.nthings.tessera.core.AriaSort;
import dev.nthings.tessera.css.CssLength;
import java.util.ArrayList;
import java.util.HashSet;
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
    var orders = new LinkedHashMap<Integer, TableOrder>();
    var keys = new HashSet<String>();
    TableColumn<R, ?> sorted = null;
    for (var i = 0; i < columns.size(); i++) {
      var column = columns.get(i);
      headings.add(column.heading());
      var width = column.width();
      sized |= width != null;
      widths[i] = width == null ? CssLength.auto() : width;
      var sortKey = column.sortKey();
      if (sortKey != null) {
        if (!keys.add(sortKey)) {
          throw new IllegalArgumentException("Duplicate table sort key: " + sortKey);
        }
        orders.put(i, column.ascending());
        if (order != null && order.key().equals(sortKey)) {
          sorted = column;
        }
      }
    }
    var head = TableGrid.head(new Row(headings, null));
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
      body = ordered(rows, sorted, order.direction());
    }
    var grid =
        body.isEmpty()
            ? TableGrid.of(head)
            : TableGrid.of(head, new Section(SectionKind.BODY, body));
    var table = new DataTable(caption, grid, orders, order).scopeId(scopeId);
    return sized ? table.columnWidths(widths) : table;
  }

  private record Ranked<V>(@Nullable V value, Row row) {}

  /// Capture the selected column's value type once. Each extractor runs once per item, including
  /// the value shared between rendering and comparison.
  private <V> List<Row> ordered(
      Iterable<? extends R> rows, TableColumn<R, V> sorted, AriaSort direction) {
    var ranked = new ArrayList<Ranked<V>>();
    for (var item : rows) {
      var value = sorted.value(item);
      ranked.add(new Ranked<>(value, row(item, sorted, sorted.cell(value))));
    }
    var order = sorted.compare(direction);
    ranked.sort((left, right) -> order.compare(left.value(), right.value()));
    return ranked.stream().map(Ranked::row).toList();
  }

  private Row row(R item, @Nullable TableColumn<R, ?> sorted, @Nullable Cell prepared) {
    var cells = new ArrayList<TableGrid.Entry>(columns.size());
    for (var column : columns) {
      cells.add(column == sorted ? Objects.requireNonNull(prepared) : column.read(item));
    }
    return new Row(cells, Objects.requireNonNull(key.apply(item)));
  }
}
