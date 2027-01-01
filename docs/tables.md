# Tables

Build accessible data tables from an immutable logical grid (`TableGrid`) rendered inside a keyboard-scrollable container (`DataTable`). Both types live in `dev.nthings.tessera.components` and are portable across static pages and browser roots.

## Build from typed rows

Use `TableColumn` for a list of records. Each column takes one value from each
record, then uses that value for comparison, formatting and styling. `TableColumns`
projects the data to the same grid as a hand-built table. Keep the column definitions
and reuse them across reports or renders.

```java
record Reading(String name, int millis) {}
var readings = List.of(new Reading("Catalog", 9), new Reading("Checkout", 100));
var name = TableColumn.of("Service", Reading::name).rowHeader();
var latency = TableColumn.of("Latency", Reading::millis)
    .width(rem(10)).align(TableGrid.Align.NUMERIC)
    .format(ms -> ms + " ms")
    .styles((ms, cell) -> cell.fontWeight(ms >= 100 ? 700 : 400))
    .sortable("latency", Integer::compare);
var columns = TableColumns.of(Reading::name, name, latency);
var report = columns.table("services", "Request latency", readings, latency.descending())
    .tableLayout(TableLayout.FIXED)
    .stackBelow(rem(30));
```

The first argument to `TableColumns.of` gives each row a stable, unique key.
The first two arguments to `table` name the ID scope and visible caption.
Give each enclosing scope a stable ID too, such as `DocLayout.of().scopeId("docs")`.
Use `render(value -> ...)` for rich content. A missing value gives an empty cell,
skips value callbacks and sorts last in either direction. Equal values retain
the source order. If you omit the order, the table preserves input order.

The sort key is independent of the visible label. A static table reports its
current order with `aria-sort`. To offer another order, publish the corresponding
routes and supply a link for each sortable heading.

```java
var linked = report.sortHeaders((label, next) ->
    a("/services/" + next.key() + "/"
        + (next.descending() ? "down/" : "up/")).child(label));
```

Header controls stay reachable on narrow cards. Empty results retain the column
headers. Use `tessera examples show columns` for a standalone report.

## Add live sorting

Keep a `TableOrder` in your browser application. Initialize it with
`latency.descending()` to show the slowest services first. Build a fresh report
on each render and use `LiveTable` from `dev.nthings.tessera.browser`.

```java
private LiveTable view() {
  var report = columns.table("services", "Request latency", readings, order)
      .stackBelow(rem(30));
  return LiveTable.of(report, next -> order = next);
}
```

The header buttons toggle the active column or start a new one in ascending
order. A click, Enter or Space requests the next order and schedules a render.
The controls remain in the same headers when the table switches to cards. A
stable row key keeps native state such as an open disclosure with its record.
Try `tessera examples check sorting` or open the browser showcase at `/tables/`.
The same report at `/tables/static/` works without a browser root.

## Structure a logical grid

`TableGrid.of(...)` organizes rows into `head(...)`, `body(...)`, and `foot(...)` row groups, in that order. Include at most one `head` and one `foot` group, and use a separate `body` group for each logical section of data.

```mermaid
erDiagram
    accTitle: TableGrid logical structure
    accDescr: A TableGrid contains optional head and foot groups and any number of body groups, each composed of uniform-width rows of cells or merge continuations.
    TABLE_GRID ||--o| HEAD_GROUP : "at most one"
    TABLE_GRID ||--o{ BODY_GROUP : "any number"
    TABLE_GRID ||--o| FOOT_GROUP : "at most one"
    HEAD_GROUP ||--|{ ROW : contains
    BODY_GROUP ||--|{ ROW : contains
    FOOT_GROUP ||--|{ ROW : contains
    ROW ||--|{ SLOT : "fixed column count"
```

Every row has one slot per logical column. Use OTSL continuation tokens (`TableGrid.Merge`) to span cells cleanly:

```java
import static dev.nthings.tessera.components.TableGrid.*;
import static dev.nthings.tessera.components.TableGrid.Merge.*;

var grid =
    TableGrid.of(
        head(
            row(columnHeader("Region"), columnHeader("2026"), LEFT),
            row(UP, columnHeader("Q1"), columnHeader("Q2"))),
        body(
            row(rowHeader("East"), data("12"), data("15")),
            row(rowHeader("West"), data("9"), data("11"))));

var table = DataTable.of("Quarterly sales", grid).scopeId("sales").stickyHead().stickyFirstColumn();
```

| Slot | Meaning |
| --- | --- |
| `LEFT` | Extends the owning cell to its left across the first row of a horizontal span |
| `UP` | Extends the owning cell above it down the first column of a vertical span |
| `BOTH` | Fills the interior where both horizontal and vertical spans meet (for example, `row(data("A"), LEFT)` above `row(UP, BOTH)`) |
| `empty()` | Creates an independent empty cell |

Grid construction validates topology immediately and throws `IllegalArgumentException` for ragged rows, missing merge neighbors, non-rectangular spans, or merges that cross row-group boundaries. Grid topology is immutable; individual cell contents follow the standard mutable element-builder contract.

## Caption a table

Every table needs a plain caption. It appears above the table and names the scroll region for assistive technology, so tables on one page need distinct captions.

| Need | Call |
| --- | --- |
| Emphasis, a link or a line break in the caption | `.caption(text("Energy, in "), em("TWh"))` |
| The same visible words above several tables | Distinct plain captions, with the shared words in `.caption(...)` |
| No visible caption, because the text around the table introduces it | `.hideCaption()` |

```java
var first = DataTable.of("Results, 2025", grid2025).caption(text("Results"));
var second = DataTable.of("Results, 2026", grid2026).caption(text("Results"));
```

Content passed to `caption` replaces what readers see. The plain caption keeps naming the region.

## Classify headers and align cells

`TableGrid` distinguishes four header roles so `DataTable` can name each cell. A flat grid, with one head row, no merged cells and no section headers or foot, needs only the `scope` of its headers. Other grids, and tables in card mode, also get table-local IDs and accurate HTML `headers` attributes:

| Cell factory | Role and header scope |
| --- | --- |
| `columnHeader(...)` | Labels cells in its column. Headers in `head` apply to all later groups; headers inside another group apply only within that group. |
| `rowHeader(...)` | Labels cells to its right in the same row |
| `sectionHeader(...)` | Names a `body` group and labels data and row-header cells within that group |
| `cornerHeader(...)` | Marks the intersection of row and column headers without associating it with data cells |
| `data(...)` | Standard table data cell |

Every cell factory accepts plain text or any `Content`, including links, code spans, or nested tables. When a column header contains rich elements and the table uses card mode, pass `columnHeader(plainTextLabel, content)` so card labels remain readable plain text.

Control cell alignment with `cell.withAlign(TableGrid.Align)`:

- `NUMERIC` aligns values to the inline end with tabular numerals.
- `START`, `CENTER`, and `END` control standard inline alignment.

Use `withStyles` to style the native cell. The same method works for a header, a
total or a data value. Specify widths in logical column order, including any slots
a merged header spans. The browser distributes the space left over to auto columns.

```java
var total = data("24,000").withAlign(NUMERIC).withStyles(s -> s.fontWeight(700));
var report = DataTable.of("Orders",
        TableGrid.of(head(row(columnHeader("Region"), columnHeader("Total"))),
            body(row(rowHeader("East"), total))))
    .columnWidths(auto(), ch(14))
    .tableLayout(TableLayout.FIXED);
```

`columnWidths` emits a native `colgroup` after the caption. Automatic table layout
also considers cell content. Fixed layout uses the declared widths and first row.
For rows that move in a live table, use `row(...).keyed(id)` with a stable key
and give the table a `scopeId`.

## Scroll, stick, and stack on narrow viewports

`DataTable.of(caption, grid)` wraps the table in a labelled, keyboard-scrollable region that scrolls horizontally whenever columns exceed the container width. A shadow marks each edge that hides columns.

| Option | Behavior |
| --- | --- |
| `stickyHead()` | Keeps the entire `head` group, including multi-row headers, in view while the page scrolls past the table |
| `stickyHead(CssLength)` | As above, at a distance from the top of the window, such as the height of a sticky page header |
| `stickyFirstColumn()` | Pins row headers starting in logical column 0 while remaining columns scroll horizontally |
| `stackBelow(CssLength)` | Switches body rows into labelled cards below the given container width |

`stickyHead()` and `stickyFirstColumn()` are independent. In Firefox the head scrolls with the table for now: see [Platform features](browser-support.md#platform-features).

To scroll a long table inside a box of its own, limit the height of its region. The head then sticks to the region in both browsers.

```java
table.stickyHead().scopeStyles(s -> s.root(r -> r.overflow(Overflow.AUTO).maxBlockSize(rem(30))));
```

In card mode every row below the head becomes a card, and a section header becomes the heading of the cards after it. Each value carries the labels of its column headers, joined when the head has several rows, as in `2026, Q1: 12`. Card mode needs a grid in which each row can stand alone:

1. The `head` holds only column and corner headers, in one or more rows.
2. The `body` and `foot` groups hold data, row headers and section headers. A cell may span columns.
3. No cell below the head spans rows. Repeat the cell in each of those rows instead.

`stackBelow` throws `IllegalArgumentException` for other grids.

Visible cell labels are hidden from assistive technology because the emitted `headers` attributes already name each cell. Stacking resets numeric alignment and sticky row headers so every card reads cleanly from inline start to end.

### Place wide tables beside an outline

[`DocLayout`](documents.md) keeps text at a readable width. A table whose columns do not fit that width extends into the free space beside the text, up to the outline, and scrolls only after that. This applies to a table placed in the layout itself, in a plain `section()`, or in a `Section` whose surface is `GHOST` or `FLAT`. Tables with `stackBelow` keep the width of the text. To keep another table there too, set its limit: `scopeStyles(s -> s.root(r -> r.maxInlineSize(pct(100))))`.

## Print a table

Paper and PDF cannot scroll, so a printed table shows every column and repeats its head on each page. A table with more than six columns prints in smaller type and may shrink the whole page to fit. Words that still do not fit break across lines, while `NUMERIC` cells stay whole. For more than about 15 columns, print in landscape.

Override the printed form like any other style, for example `scopeStyles(s -> s.on(Media.PRINT, p -> p.select(":scope > table", t -> t.fontSize(px(9)))))`.
