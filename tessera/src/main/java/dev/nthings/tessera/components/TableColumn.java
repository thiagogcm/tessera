package dev.nthings.tessera.components;

import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Declarations;
import dev.nthings.tessera.foundation.FluentBuilder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/// A column of a flat [DataTable]. Supply a typed value extractor and optionally refine how its
/// values are displayed, styled and compared. Pass columns to [TableColumns#of].
///
/// ```java
/// var latency = TableColumn.of("P99", Reading::millis)
///     .width(CssLength.ch(12)).align(TableGrid.Align.NUMERIC)
///     .format(ms -> ms + " ms")
///     .styles((ms, cell) -> cell.fontWeight(ms > 100 ? 700 : 400))
///     .sortable("latency", Integer::compare);
/// ```
///
/// @param <R> one source row
/// @param <V> the column value before formatting
public final class TableColumn<R, V> implements FluentBuilder<TableColumn<R, V>> {
  private final String label;
  private final Function<R, @Nullable V> extract;
  private Function<? super V, ? extends Content> render = value -> Elements.text(value.toString());
  private @Nullable BiConsumer<V, Declarations> style;
  private TableGrid.Align align = TableGrid.Align.START;
  private @Nullable CssLength width;
  private boolean rowHeader;
  private @Nullable Sort<V> sort;

  /// The key that names a sortable column in a [TableOrder], and the order of its values.
  private record Sort<V>(String key, Comparator<? super V> compare) {}

  private TableColumn(String label, Function<R, @Nullable V> extract) {
    if (label.isBlank()) {
      throw new IllegalArgumentException("A table column needs a label");
    }
    this.label = label;
    this.extract = Objects.requireNonNull(extract);
  }

  /// Extracts one value per row. Missing values render an empty cell, skip value callbacks and sort
  /// last in either direction.
  public static <R, V> TableColumn<R, V> of(String label, Function<R, @Nullable V> extract) {
    return new TableColumn<>(label, extract);
  }

  @Override
  public TableColumn<R, V> self() {
    return this;
  }

  /// Uses a native row header for each value. A row header labels the cells to its right.
  public TableColumn<R, V> rowHeader() {
    rowHeader = true;
    return this;
  }

  /// Sets the width of this logical column using a native `col`.
  public TableColumn<R, V> width(CssLength width) {
    this.width = Objects.requireNonNull(width);
    return this;
  }

  /// Aligns the header and body cells. Numeric columns use tabular numerals.
  public TableColumn<R, V> align(TableGrid.Align alignment) {
    align = Objects.requireNonNull(alignment);
    return this;
  }

  /// Displays formatted text in place of the default string representation.
  public TableColumn<R, V> format(Function<? super V, String> format) {
    return render(value -> Elements.text(format.apply(value)));
  }

  /// Displays portable content such as a link, badge or inline chart.
  public TableColumn<R, V> render(Function<? super V, ? extends Content> render) {
    this.render = Objects.requireNonNull(render);
    return this;
  }

  /// Styles the body cell itself from its value. Successive refinements run in order.
  public TableColumn<R, V> styles(BiConsumer<V, Declarations> block) {
    style = style == null ? Objects.requireNonNull(block) : style.andThen(block);
    return this;
  }

  /// Enables ordering on the unformatted value. The key must be stable and unique among sortable
  /// columns in the table. The label can change independently.
  public TableColumn<R, V> sortable(String key, Comparator<? super V> compare) {
    if (key.isBlank()) {
      throw new IllegalArgumentException("A sortable column needs a nonblank key");
    }
    sort = new Sort<>(key, Objects.requireNonNull(compare));
    return this;
  }

  /// An ascending order for this sortable column.
  public TableOrder ascending() {
    return new TableOrder(requiredSort().key(), false);
  }

  /// A descending order for this sortable column.
  public TableOrder descending() {
    return new TableOrder(requiredSort().key(), true);
  }

  private Sort<V> requiredSort() {
    if (sort == null) {
      throw new IllegalStateException("Column " + label + " has no comparator");
    }
    return sort;
  }

  @Nullable String sortKey() {
    return sort == null ? null : sort.key();
  }

  @Nullable CssLength width() {
    return width;
  }

  private record Ranked<R, V>(R row, @Nullable V value) {}

  /// Rank and display each row using the same reading. Render only after sorting.
  List<TableGrid.Row> sorted(
      Iterable<? extends R> rows,
      boolean descending,
      BiFunction<R, TableGrid.Cell, TableGrid.Row> renderRow) {
    var ranked = new ArrayList<Ranked<R, V>>();
    for (var row : rows) {
      ranked.add(new Ranked<>(row, extract.apply(row)));
    }
    var compare = requiredSort().compare();
    var order = Comparator.<@Nullable V>nullsLast(descending ? compare.reversed() : compare);
    ranked.sort((left, right) -> order.compare(left.value(), right.value()));
    return ranked.stream().map(r -> renderRow.apply(r.row(), cellFor(r.value()))).toList();
  }

  TableGrid.Cell heading() {
    return TableGrid.columnHeader(label).withAlign(align);
  }

  TableGrid.Cell cell(R row) {
    return cellFor(extract.apply(row));
  }

  private TableGrid.Cell cellFor(@Nullable V value) {
    var content = value == null ? Elements.empty() : render.apply(value);
    var cell =
        (rowHeader ? TableGrid.rowHeader(content) : TableGrid.data(content)).withAlign(align);
    var block = style;
    return value == null || block == null ? cell : cell.withStyles(s -> block.accept(value, s));
  }
}
