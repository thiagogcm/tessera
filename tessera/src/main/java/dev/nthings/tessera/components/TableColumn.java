package dev.nthings.tessera.components;

import dev.nthings.tessera.core.AriaSort;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Declarations;
import dev.nthings.tessera.foundation.FluentBuilder;
import java.util.Comparator;
import java.util.Objects;
import java.util.function.BiConsumer;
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
  private Function<? super V, ? extends IntoElement> render =
      value -> Elements.text(value.toString());
  private @Nullable BiConsumer<V, Declarations> style;
  private TableGrid.Align align = TableGrid.Align.START;
  private @Nullable CssLength width;
  private boolean rowHeader;
  private @Nullable String sortKey;
  private @Nullable Comparator<? super V> comparator;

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
  public TableColumn<R, V> render(Function<? super V, ? extends IntoElement> render) {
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
    sortKey = key;
    comparator = Objects.requireNonNull(compare);
    return this;
  }

  /// An ascending order for this sortable column.
  public TableOrder ascending() {
    return new TableOrder(requiredKey(), AriaSort.ASCENDING);
  }

  /// A descending order for this sortable column.
  public TableOrder descending() {
    return new TableOrder(requiredKey(), AriaSort.DESCENDING);
  }

  private String requiredKey() {
    if (sortKey == null) {
      throw new IllegalStateException("Column " + label + " has no comparator");
    }
    return sortKey;
  }

  @Nullable String sortKey() {
    return sortKey;
  }

  @Nullable CssLength width() {
    return width;
  }

  Comparator<@Nullable V> compare(AriaSort direction) {
    var order = Objects.requireNonNull(comparator);
    return Comparator.nullsLast(direction == AriaSort.ASCENDING ? order : order.reversed());
  }

  TableGrid.Cell heading() {
    return TableGrid.columnHeader(label).withAlign(align);
  }

  @Nullable V value(R row) {
    return extract.apply(row);
  }

  TableGrid.Cell read(R row) {
    return cell(value(row));
  }

  TableGrid.Cell cell(@Nullable V value) {
    var content = value == null ? Elements.empty() : render.apply(value);
    var cell =
        (rowHeader ? TableGrid.rowHeader(content) : TableGrid.data(content)).withAlign(align);
    var block = style;
    return value == null || block == null ? cell : cell.withStyles(s -> block.accept(value, s));
  }
}
