package dev.nthings.tessera.components;

import com.google.errorprone.annotations.CheckReturnValue;
import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.Element;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.css.StyleBlock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.SequencedSet;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/// A rectangular table described by OTSL cells and continuation slots. Each row has one entry per
/// logical column: [Merge#LEFT] extends a cell horizontally, [Merge#UP] vertically, and
/// [Merge#BOTH] fills the interior of a cell spanning both axes. An empty cell is [#empty()].
///
/// Build rows with [#row], group them with [#head], [#body] and [#foot], then call [#of].
/// Construction resolves merges and rejects ragged rows, invalid continuations and nonrectangular
/// cells. Cells never span row groups. The resolved topology is immutable; authored element content
/// follows Tessera's usual mutable builder contract.
public final class TableGrid {

  public sealed interface Entry permits Cell, Merge {}

  public enum Merge implements Entry {
    LEFT,
    UP,
    BOTH
  }

  public enum Kind {
    DATA,
    COLUMN_HEADER,
    ROW_HEADER,
    CORNER_HEADER,
    SECTION_HEADER
  }

  public enum Align {
    START,
    CENTER,
    END,
    NUMERIC
  }

  public enum SectionKind {
    HEAD,
    BODY,
    FOOT
  }

  /// Content and semantics of one anchor. `label` supplies plain text for card-mode column labels;
  /// it is explicit when a column header contains rich markup.
  @CheckReturnValue
  public record Cell(
      Kind kind, Element content, String label, Align align, @Nullable StyleBlock styles)
      implements Entry {
    public Cell withAlign(Align alignment) {
      return new Cell(kind, content, label, alignment, styles);
    }

    /// Styles the `th` or `td` itself. Repeated calls apply in order.
    public Cell withStyles(StyleBlock block) {
      return new Cell(
          kind,
          content,
          label,
          align,
          styles == null ? Objects.requireNonNull(block) : styles.andThen(block));
    }
  }

  /// A key gives the row and its controls stable identity when rows move in a live table.
  @CheckReturnValue
  public record Row(List<Entry> entries, @Nullable String key) {
    public Row {
      entries = List.copyOf(entries);
      if (key != null && key.isBlank()) {
        throw new IllegalArgumentException("A table row needs a nonblank key");
      }
    }

    /// Use a distinct nonblank key in the group and give the enclosing table a [DataTable#scopeId].
    public Row keyed(String key) {
      return new Row(entries, Objects.requireNonNull(key));
    }
  }

  public record Section(SectionKind kind, List<Row> rows) {
    public Section {
      rows = List.copyOf(rows);
    }
  }

  /// One resolved cell, with zero-based global row and column coordinates. Continuation slots have
  /// no anchor of their own.
  record Anchor(Cell cell, int row, int column, int rowSpan, int columnSpan, int group) {}

  /// Resolved rows contain only anchors starting in that row, in column order. A row entirely
  /// covered by cells from above has an empty anchor list.
  record ResolvedRow(@Nullable String key, List<Anchor> cells) {
    ResolvedRow {
      cells = List.copyOf(cells);
    }
  }

  record Group(SectionKind kind, List<ResolvedRow> rows) {}

  /// Names each anchor of a grid apart, since no two start in one slot.
  private static final Comparator<Anchor> READING_ORDER =
      Comparator.comparingInt(Anchor::row).thenComparingInt(Anchor::column);

  private final int columns;

  private final List<Group> groups;
  private final List<Anchor> cells;
  private final Map<ColumnKey, List<Anchor>> columnHeaders = new HashMap<>();
  private final Map<Integer, List<Anchor>> rowHeaders = new HashMap<>();
  private final Map<Integer, List<Anchor>> sectionHeaders = new HashMap<>();

  private TableGrid(int columns, List<Group> groups) {
    this.columns = columns;
    this.groups = List.copyOf(groups);
    cells =
        groups.stream()
            .flatMap(g -> g.rows().stream())
            .flatMap(row -> row.cells().stream())
            .toList();
    for (var anchor : cells) {
      switch (anchor.cell().kind()) {
        case COLUMN_HEADER -> {
          for (var c = anchor.column(); c < anchor.column() + anchor.columnSpan(); c++) {
            columnHeaders
                .computeIfAbsent(new ColumnKey(anchor.group(), c), _ -> new ArrayList<>())
                .add(anchor);
          }
        }
        case ROW_HEADER -> {
          for (var r = anchor.row(); r < anchor.row() + anchor.rowSpan(); r++) {
            rowHeaders.computeIfAbsent(r, _ -> new ArrayList<>()).add(anchor);
          }
        }
        case SECTION_HEADER ->
            sectionHeaders.computeIfAbsent(anchor.group(), _ -> new ArrayList<>()).add(anchor);
        case DATA, CORNER_HEADER -> {}
      }
    }
  }

  public static Cell data(String text) {
    return data(Elements.text(text));
  }

  public static Cell data(Content content) {
    return cell(Kind.DATA, "", content);
  }

  public static Cell empty() {
    return data(Elements.empty());
  }

  public static Cell columnHeader(String label) {
    return columnHeader(label, Elements.text(label));
  }

  public static Cell columnHeader(String label, Content content) {
    return cell(Kind.COLUMN_HEADER, label, content);
  }

  public static Cell rowHeader(String text) {
    return rowHeader(Elements.text(text));
  }

  public static Cell rowHeader(Content content) {
    return cell(Kind.ROW_HEADER, "", content);
  }

  /// Header at the intersection of row and column headings; it does not label data cells.
  public static Cell cornerHeader(String text) {
    return cornerHeader(Elements.text(text));
  }

  /// As [#cornerHeader(String)], with any content.
  public static Cell cornerHeader(Content content) {
    return cell(Kind.CORNER_HEADER, "", content);
  }

  /// Labels the cells in its body group. Use a separate [#body] for each section.
  public static Cell sectionHeader(String text) {
    return sectionHeader(Elements.text(text));
  }

  /// As [#sectionHeader(String)], with any content.
  public static Cell sectionHeader(Content content) {
    return cell(Kind.SECTION_HEADER, "", content);
  }

  private static Cell cell(Kind kind, String label, Content content) {
    return new Cell(kind, content.intoElement(), label, Align.START, null);
  }

  public static Row row(Entry... entries) {
    return new Row(List.of(entries), null);
  }

  public static Section head(Row... rows) {
    return new Section(SectionKind.HEAD, List.of(rows));
  }

  public static Section body(Row... rows) {
    return new Section(SectionKind.BODY, List.of(rows));
  }

  public static Section foot(Row... rows) {
    return new Section(SectionKind.FOOT, List.of(rows));
  }

  /// Resolves and validates the grid. Head and foot groups occur at most once, in that order around
  /// any body groups. Groups must contain rows, and rows must contain entries.
  public static TableGrid of(Section... sections) {
    var groups = new ArrayList<Group>();
    var columns = 0;
    var rowOffset = 0;
    var previous = -1;
    for (var section : sections) {
      var order = section.kind().ordinal();
      if (order < previous || (order == previous && section.kind() != SectionKind.BODY)) {
        throw new IllegalArgumentException("Table groups must be head, bodies, then foot");
      }
      previous = order;
      if (section.rows().isEmpty()) {
        throw new IllegalArgumentException("Table groups must contain rows");
      }
      if (columns == 0) {
        columns = section.rows().getFirst().entries().size();
      }
      if (columns == 0) {
        throw new IllegalArgumentException("Table rows must contain entries");
      }
      groups.add(resolve(section, columns, rowOffset, groups.size()));
      rowOffset += section.rows().size();
    }
    if (groups.isEmpty()) {
      throw new IllegalArgumentException("A table grid must contain a row group");
    }
    return new TableGrid(columns, groups);
  }

  int columns() {
    return columns;
  }

  List<Group> groups() {
    return groups;
  }

  /// The cells that start in the first row, which holds the column headers of a flat grid.
  List<Anchor> firstRow() {
    return groups.getFirst().rows().getFirst().cells();
  }

  /// Headers associated with `target`, in reading order. Column headers label overlapping columns
  /// below them, row headers label overlapping rows to their right, and section headers label their
  /// body group. Column headers in a head group apply to subsequent groups.
  SequencedSet<Anchor> headers(Anchor target) {
    var found = new TreeSet<>(READING_ORDER);
    for (var c = target.column(); c < target.column() + target.columnSpan(); c++) {
      addLabels(target, columnHeaders.get(new ColumnKey(target.group(), c)), found);
      if (target.group() > 0 && groups.getFirst().kind() == SectionKind.HEAD) {
        addLabels(target, columnHeaders.get(new ColumnKey(0, c)), found);
      }
    }
    for (var r = target.row(); r < target.row() + target.rowSpan(); r++) {
      addLabels(target, rowHeaders.get(r), found);
    }
    addLabels(target, sectionHeaders.get(target.group()), found);
    return found;
  }

  private static void addLabels(
      Anchor target, @Nullable List<Anchor> candidates, Set<Anchor> found) {
    if (candidates != null) {
      for (var header : candidates) {
        if (header != target && labels(header, target)) {
          found.add(header);
        }
      }
    }
  }

  private record ColumnKey(int group, int column) {}

  /// Whether candidate `header` labels `target`. [#headers] collects candidates from the indexes,
  /// which already hold only headers in `target`'s group (or a leading head group) that overlap its
  /// columns or rows, so only the header's position before `target` remains to check.
  private static boolean labels(Anchor header, Anchor target) {
    return switch (header.cell().kind()) {
      case COLUMN_HEADER -> header.row() + header.rowSpan() <= target.row();
      case ROW_HEADER -> header.column() + header.columnSpan() <= target.column();
      case SECTION_HEADER ->
          target.cell().kind() == Kind.DATA || target.cell().kind() == Kind.ROW_HEADER;
      case DATA, CORNER_HEADER -> false;
    };
  }

  /// Whether one row of column headers names the data and row headers of every body, without spans.
  boolean isFlat() {
    if (groups.getFirst().kind() != SectionKind.HEAD || groups.getFirst().rows().size() != 1) {
      return false;
    }
    return cells.stream().allMatch(c -> c.rowSpan() == 1 && c.columnSpan() == 1)
        && firstRow().stream().allMatch(c -> c.cell().kind() == Kind.COLUMN_HEADER)
        && groups.stream().skip(1).allMatch(g -> g.kind() == SectionKind.BODY)
        && cells.stream()
            .filter(c -> c.group() > 0)
            .allMatch(c -> c.cell().kind() == Kind.DATA || c.cell().kind() == Kind.ROW_HEADER);
  }

  /// Whether each row below the head can stand alone as a card: the head names the columns, and no
  /// cell belongs to several rows.
  boolean isStackable() {
    return groups.getFirst().kind() == SectionKind.HEAD
        && cells.stream()
            .allMatch(c ->
                switch (c.cell().kind()) {
                  case COLUMN_HEADER, CORNER_HEADER -> c.group() == 0;
                  case DATA, ROW_HEADER, SECTION_HEADER -> c.group() > 0 && c.rowSpan() == 1;
                });
  }

  /// What a card calls `target`: the labels of its column headers, from the outermost in.
  String cardLabel(Anchor target) {
    return headers(target).stream()
        .filter(header -> header.cell().kind() == Kind.COLUMN_HEADER)
        .map(header -> header.cell().label())
        .filter(label -> !label.isBlank())
        .collect(Collectors.joining(", "));
  }

  /// Finds the span of each cell from the merges that continue it: the run of [Merge#LEFT] to its
  /// right, the run of [Merge#UP] below it, and [Merge#BOTH] in every slot between them.
  private static Group resolve(Section section, int columns, int offset, int group) {
    var rows = section.rows();
    for (var r = 0; r < rows.size(); r++) {
      if (rows.get(r).entries().size() != columns) {
        throw new IllegalArgumentException(
            "Table row " + (offset + r) + " must have " + columns + " slots");
      }
    }
    var covered = new boolean[rows.size()][columns];
    var resolved = new ArrayList<ResolvedRow>(rows.size());
    for (var r = 0; r < rows.size(); r++) {
      var anchors = new ArrayList<Anchor>();
      for (var c = 0; c < columns; c++) {
        switch (rows.get(r).entries().get(c)) {
          case Cell cell -> {
            if (cell.kind() == Kind.SECTION_HEADER && section.kind() != SectionKind.BODY) {
              throw new IllegalArgumentException("Section headers belong in body groups");
            }
            var width = 1;
            while (c + width < columns && rows.get(r).entries().get(c + width) == Merge.LEFT) {
              width++;
            }
            var height = 1;
            while (r + height < rows.size() && rows.get(r + height).entries().get(c) == Merge.UP) {
              height++;
            }
            for (var y = r; y < r + height; y++) {
              for (var x = c; x < c + width; x++) {
                if (y > r && x > c && rows.get(y).entries().get(x) != Merge.BOTH) {
                  throw new IllegalArgumentException(
                      "Nonrectangular table cell at row " + (offset + r) + ", column " + c);
                }
                covered[y][x] = true;
              }
            }
            anchors.add(new Anchor(cell, offset + r, c, height, width, group));
          }
          case Merge merge -> {
            if (!covered[r][c]) {
              throw new IllegalArgumentException(
                  "Invalid " + merge + " merge at row " + (offset + r) + ", column " + c);
            }
          }
        }
      }
      resolved.add(new ResolvedRow(rows.get(r).key(), anchors));
    }
    return new Group(section.kind(), List.copyOf(resolved));
  }
}
