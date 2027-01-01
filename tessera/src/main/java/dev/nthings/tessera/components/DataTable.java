package dev.nthings.tessera.components;

import dev.nthings.tessera.components.TableGrid.Anchor;
import dev.nthings.tessera.components.TableGrid.Kind;
import dev.nthings.tessera.core.AriaSort;
import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.Element;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.Container;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.GridPlacement;
import dev.nthings.tessera.css.Media;
import dev.nthings.tessera.css.Overflow;
import dev.nthings.tessera.css.TableLayout;
import dev.nthings.tessera.css.TextAlign;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.internal.foundation.Identifiers;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import org.jspecify.annotations.Nullable;

/// A captioned [TableGrid] in a labelled, keyboard-scrollable region. Cells emit native table
/// markup with resolved spans, and header references where a header's `scope` is not enough. Create
/// one with [#of] for merged cells or [TableColumns#table] for typed rows and sortable columns.
///
/// Scrolling is the default narrow layout. [#stackBelow] enables labelled cards. Sticky head groups
/// and the first row-header column are opt-in. All generated ids are local to the table's
/// [#scopeId(String)]; unnamed instances use `data-table-<n>`.
public final class DataTable extends BuiltinScope<DataTable> {

  private static final Container TABLE = Container.unnamed(Container.Type.INLINE_SIZE);
  private static final String CELLS =
      ":scope > table > :is(thead, tbody, tfoot) > tr > :is(th, td)";
  private static final String CARDS = ":scope > table > :is(tbody, tfoot) > tr";
  private static final String STICKY_CELLS = CELLS + "[data-sticky]";

  /// Tables with more columns than this are set in small type on paper.
  private static final int WIDE_COLUMNS = 6;

  /// A shadow at each edge of the region that hides columns, drawn from a sticky sliver in the grid
  /// cell of the table. Its scroll timeline has no progress in a region that does not scroll, which
  /// leaves it transparent. The effect follows the reader's scrolling and moves nothing, so it also
  /// shows when they ask for reduced motion.
  private static final String EDGE_SHADOWS =
      ":scope::before,:scope::after{content:\"\";grid-area:1/1;position:sticky;z-index:3;"
          + "inline-size:1px;pointer-events:none;opacity:0;box-shadow:0 0 .75rem .25rem "
          + Tokens.TEXT_PRIMARY.mixTransparent(30).toCss()
          + ";animation:tessera-table-start linear both;animation-timeline:scroll(nearest inline)}"
          + ":scope::before{inset-inline-start:-1px;justify-self:start}"
          + ":scope::after{inset-inline-end:-1px;justify-self:end;"
          + "animation-name:tessera-table-end}"
          + "@keyframes tessera-table-start{10%,to{opacity:1}}"
          + "@keyframes tessera-table-end{from,90%{opacity:1}}"
          + "@media print{:scope::before,:scope::after{display:none}}";

  private final String caption;
  private final TableGrid grid;

  /// The keys of the sortable columns by column index.
  private final Map<Integer, String> sortKeys;

  private final @Nullable TableOrder order;
  private @Nullable Element captionContent;
  private boolean captionHidden;
  private @Nullable CssLength stackBelow;
  private List<CssLength> widths = List.of();
  private TableLayout layout = TableLayout.AUTO;
  private @Nullable CssLength stickyHead;
  private boolean stickyFirstColumn;

  DataTable(
      String caption, TableGrid grid, Map<Integer, String> sortKeys, @Nullable TableOrder order) {
    if (caption.isBlank()) {
      throw new IllegalArgumentException("A table needs a caption. Use hideCaption() to show none");
    }
    this.caption = caption;
    this.grid = grid;
    this.sortKeys = sortKeys;
    this.order = order;
  }

  /// A table of `grid`. `caption` is shown above it and names its scroll region for assistive
  /// technology, so tables on one page need distinct captions. To show other content, or the same
  /// words above several tables, add [#caption]. Throws IllegalArgumentException if it is blank.
  public static DataTable of(String caption, TableGrid grid) {
    return new DataTable(caption, grid, Map.of(), null);
  }

  /// Shows `first` and `more` as the caption, such as text with emphasis, links or a line break.
  /// The plain caption of the table keeps naming its scroll region.
  public DataTable caption(Content first, Content... more) {
    captionContent = Elements.fragment(first, more);
    return this;
  }

  /// Keeps the caption for assistive technology and off the page, for a table that the text around
  /// it already introduces.
  public DataTable hideCaption() {
    captionHidden = true;
    return this;
  }

  /// Places a control on each sortable header of a [TableColumns] table. The control receives the
  /// header label with its decorative direction marker and the order to request from the
  /// application. A static site can return a link to a published order. In the browser, use
  /// `LiveTable.of(table, onOrder)` for native buttons and an automatic render after activation.
  /// The original table remains usable without controls.
  public Content sortHeaders(BiFunction<Content, TableOrder, ? extends Content> control) {
    if (sortKeys.isEmpty()) {
      throw new IllegalStateException(
          "No sortable columns. Use TableColumn.sortable on a TableColumns table");
    }
    var heads = grid.firstRow();
    var controls = new HashMap<Integer, Element>();
    sortKeys.forEach((index, key) -> {
      var current = orderOn(key);
      var next = new TableOrder(key, current != null && !current.descending());
      var content = marked(heads.get(index).cell().content(), current);
      controls.put(index, control.apply(content, next).intoElement());
    });
    return scoped(_ -> table(controls));
  }

  /// The order of the table if it is by the column with `key`.
  private @Nullable TableOrder orderOn(String key) {
    return order != null && order.key().equals(key) ? order : null;
  }

  private static Element marked(Element label, @Nullable TableOrder current) {
    var arrow = current == null ? " ↕" : current.descending() ? " ↓" : " ↑";
    return Elements.fragment(label, Elements.span(arrow).ariaHidden(true));
  }

  /// Sets the width of each logical column, including slots spanned by another cell. Use
  /// [CssLength#auto()] for a column sized by the browser.
  public DataTable columnWidths(CssLength... widths) {
    if (widths.length != grid.columns()) {
      throw new IllegalArgumentException("Expected " + grid.columns() + " column widths");
    }
    for (var width : widths) {
      var css = width.toCss();
      if (css.startsWith("-") || css.contains("anchor(")) {
        throw new IllegalArgumentException("Invalid column width: " + css);
      }
    }
    this.widths = List.of(widths);
    return this;
  }

  /// Automatic layout considers cell content. Fixed layout sizes columns from the declared widths,
  /// the first row and the available table width.
  public DataTable tableLayout(TableLayout layout) {
    this.layout = layout;
    return this;
  }

  /// Makes each row below the head a card when the table is narrower than `width`. Its cells carry
  /// the labels of their column headers, joined when the head has several rows, as in `2026, Q1`.
  /// Rich headers supply their label through [TableGrid#columnHeader(String, Content)].
  ///
  /// The grid needs a head of column and corner headers, and no such header below it. Throws
  /// IllegalArgumentException for other grids and for a cell that spans rows below the head, since
  /// it belongs to several cards.
  public DataTable stackBelow(CssLength width) {
    if (!grid.isStackable()) {
      throw new IllegalArgumentException(
          "Stacked cards need a head of column and corner headers, and no cell that spans rows below"
              + " it. Repeat such a cell in each row");
    }
    stackBelow = width;
    return this;
  }

  /// As [#stickyHead(CssLength)], at the top edge of the window.
  public DataTable stickyHead() {
    return stickyHead(CssLength.px(0));
  }

  /// Keeps the entire head group, including all its rows, in view `offset` below the top edge of
  /// the window while the page scrolls past the table. Use the height of a sticky page header as
  /// the offset. Firefox does not yet let the head leave a region that scrolls sideways, so there
  /// it scrolls with the table.
  ///
  /// To scroll the rows inside the table instead, limit the height of its region with
  /// `scopeStyles(s -> s.root(r -> r.overflow(Overflow.AUTO).maxBlockSize(...)))`. The head then
  /// sticks to the region.
  public DataTable stickyHead(CssLength offset) {
    stickyHead = offset;
    return this;
  }

  /// Sticks row headers starting in logical column zero to the scroll region's start edge. Other
  /// row-header columns scroll normally.
  public DataTable stickyFirstColumn() {
    stickyFirstColumn = true;
    return this;
  }

  @Override
  public DataTable self() {
    return this;
  }

  @Override
  void configureScope(ComponentStyle<DataTable> scope) {
    scope
        // No specificity, so that a layout such as DocLayout can give its tables more room.
        .select(
            ":where(:scope)",
            s -> s.minInlineSize(CssLength.px(0)).maxInlineSize(CssLength.pct(100)))
        .root(s ->
            s.grid()
                .overflow(Overflow.AUTO)
                .border(Border.hairline(Tokens.BORDER_SUBTLE))
                .rounded(Tokens.RADIUS_XL)
                .bg(Tokens.SURFACE_CARD))
        .select(
            ":scope > table",
            s ->
                s.gridRow(GridPlacement.at(1))
                    .gridColumn(GridPlacement.at(1))
                    .inlineSize(CssLength.pct(100))
                    .tableLayout(layout)
                    .borderSeparateZero()
                    .textAlign(TextAlign.START))
        .select(
            ":scope > table > caption",
            s ->
                s.px(Tokens.SPACE_4)
                    .py(Tokens.SPACE_3_5)
                    .fontWeight(600)
                    .textAlign(TextAlign.START)
                    .borderBlockEnd(Border.hairline(Tokens.BORDER_SUBTLE)))
        .select(
            CELLS,
            // Browsers center a `th` whose alignment nothing sets.
            s ->
                s.px(Tokens.SPACE_4)
                    .py(Tokens.SPACE_3)
                    .textAlign(TextAlign.START)
                    .borderBlockEnd(Border.hairline(Tokens.BORDER_SUBTLE)))
        .select(":scope > table > thead", s -> s.bg(Tokens.SURFACE_SUBTLE))
        .select(":scope > table > thead > tr > th", s -> s.textColor(Tokens.TEXT_MUTED))
        .select(CELLS + "[data-align=center]", s -> s.textAlign(TextAlign.CENTER))
        .select(
            CELLS + "[data-align=end], " + CELLS + "[data-align=numeric]",
            s -> s.textAlign(TextAlign.END))
        .select(CELLS + "[data-align=numeric]", s -> s.tabularNums())
        .select(CELLS + " > .table-cell-label", s -> s.hidden())
        .select(
            STICKY_CELLS,
            s -> s.sticky().insetInlineStart(CssLength.px(0)).zIndex(1).bg(Tokens.SURFACE_CARD));

    scope.stylesheet(EDGE_SHADOWS);
    if (stickyFirstColumn) {
      // The columns on that side are hidden by the sticky one, not by the edge.
      scope.stylesheet(":scope::before{display:none}");
    }
    var offset = stickyHead;
    if (offset != null) {
      // Clipping the block axis leaves the region scrolling on one axis only, so its head sticks to
      // the scroller around it on the other.
      scope
          .root(s -> s.overflow(Overflow.AUTO, Overflow.CLIP))
          .select(":scope > table > thead", s -> s.sticky().insetBlockStart(offset).zIndex(2));
    }
    if (captionHidden) {
      scope.root(s -> s.relative()).select(":scope > table > caption", s -> s.visuallyHidden());
    }
    if (layout == TableLayout.FIXED) {
      scope.select(CELLS, s -> s.overflowWrapAnywhere());
    }
    scope.on(Media.PRINT, this::configurePrint);
    var breakpoint = stackBelow;
    if (breakpoint != null) {
      scope.root(s -> s.container(TABLE));
      scope.on(
          TABLE.below(breakpoint),
          c ->
              c.select(
                      ":scope > table, :scope > table > :is(caption, tbody, tfoot), " + CARDS,
                      s -> s.block())
                  .select(":scope > table > thead:not([data-sort-controls])", s -> s.hidden())
                  .select(":scope > table > thead[data-sort-controls]", s -> s.block())
                  .select(
                      ":scope > table > thead[data-sort-controls] > tr", s -> s.flex().flexWrap())
                  .select(
                      ":scope > table > thead[data-sort-controls] > tr > th:not([data-sort])",
                      s -> s.visuallyHidden())
                  .select(
                      CARDS,
                      s ->
                          s.m(Tokens.SPACE_3)
                              .border(Border.hairline(Tokens.BORDER_SUBTLE))
                              .rounded(Tokens.RADIUS_LG))
                  // A section header is the heading of the cards after it.
                  .select(
                      CARDS + ":has(> th[scope=rowgroup]:only-child)", s -> s.border(Border.none()))
                  .select(
                      CELLS + ", " + CELLS + "[data-align]",
                      s -> s.block().textAlign(TextAlign.START))
                  .select(STICKY_CELLS, s -> s.relative())
                  .select(
                      CELLS + " > .table-cell-label",
                      s ->
                          s.inlineBlock()
                              .me(Tokens.SPACE_1)
                              .fontWeight(600)
                              .textColor(Tokens.TEXT_MUTED)));
    }
  }

  /// On paper nobody can scroll, so every column has to fit the page. Chromium shrinks a page that
  /// is too wide to two thirds of its size at most, and cuts off the rest. A wide table asks for
  /// the room its columns need within that limit, here for A4 with 2cm margins, and breaks words
  /// that still do not fit. Numbers stay whole, since a broken one misleads.
  private void configurePrint(ComponentStyle<DataTable> scope) {
    scope
        .root(s -> s.overflow(Overflow.VISIBLE))
        .select(":scope > table", s -> s.tableLayout(TableLayout.AUTO))
        .select(":scope > table > thead", s -> s.relative().insetBlockStart(CssLength.px(0)))
        .select(STICKY_CELLS, s -> s.relative())
        .select(CELLS, s -> s.overflowWrapAnywhere())
        .select(CELLS + "[data-align=numeric]", s -> s.overflowWrapBreakWord());
    if (grid.columns() > WIDE_COLUMNS) {
      var room = CssLength.rem(Math.min(grid.columns() * 5.5, 60));
      scope
          .root(s -> s.minInlineSize(CssLength.max(CssLength.pct(100), room)))
          .select(":scope > table", s -> s.fontSize(Tokens.FONT_SIZE_XS).lineHeight(1.4))
          .select(CELLS, s -> s.px(Tokens.SPACE_1).py(Tokens.SPACE_1));
    }
  }

  @Override
  TagElement expand(ViewContext context) {
    return table(Map.of());
  }

  private TagElement table(Map<Integer, Element> controls) {
    var captionRef = ElementRef.scoped("caption");
    var references = new IdentityHashMap<Anchor, ElementRef>();
    var captionEl = Elements.caption();
    var region = Elements.div().tabIndex(0).role(Role.REGION);
    if (captionContent == null) {
      region.ariaLabelledBy(captionRef);
      captionEl.id(captionRef).text(caption);
    } else {
      region.ariaLabel(caption);
      captionEl.child(captionContent);
    }
    var table = Elements.table().child(captionEl);
    if (!widths.isEmpty()) {
      var columns = Elements.colgroup();
      for (var width : widths) {
        var col = Elements.col();
        if (!width.equals(CssLength.auto())) {
          col.inlineSize(width);
        }
        columns.child(col);
      }
      table.child(columns);
    }
    var groupNumber = 0;
    for (var group : grid.groups()) {
      groupNumber++;
      var section =
          switch (group.kind()) {
            case HEAD ->
                Elements.thead().onlyIf(!controls.isEmpty(), h -> h.boolAttr("data-sort-controls"));
            case BODY -> Elements.tbody();
            case FOOT -> Elements.tfoot();
          };
      for (var row : group.rows()) {
        var tr = Elements.tr();
        for (var cell : row.cells()) {
          tr.child(renderCell(cell, references, controls));
        }
        var key = row.key();
        section.child(key == null ? tr : tr.key(groupNumber + "/" + key));
      }
      table.child(section);
    }
    return region.child(table);
  }

  private TagElement renderCell(
      Anchor anchor, Map<Anchor, ElementRef> references, Map<Integer, Element> controls) {
    var cell = anchor.cell();
    // In a flat grid, the scope of each header names the same cells at a fraction of the markup.
    // Cards hide the head row, so their cells still have to name it.
    var explicitHeaders = stackBelow != null || !grid.isFlat();
    var tag = cell.kind() == Kind.DATA ? Elements.td() : Elements.th();
    tag.ifPresent(cell.styles(), TagElement::styles);
    if (cell.align() != TableGrid.Align.START) {
      tag.attr("data-align", Identifiers.fromConstant(cell.align().name()));
    }
    if (anchor.rowSpan() > 1) {
      tag.attr("rowspan", Integer.toString(anchor.rowSpan()));
    }
    if (anchor.columnSpan() > 1) {
      tag.attr("colspan", Integer.toString(anchor.columnSpan()));
    }
    if (explicitHeaders && cell.kind() != Kind.DATA) {
      tag.id(references.computeIfAbsent(anchor, _ -> ElementRef.anonymous()));
    }
    switch (cell.kind()) {
      case COLUMN_HEADER -> {
        if (anchor.columnSpan() == 1) {
          tag.attr("scope", "col");
        }
      }
      case ROW_HEADER -> {
        if (stickyFirstColumn && anchor.column() == 0) {
          tag.boolAttr("data-sticky");
        }
        if (anchor.rowSpan() == 1) {
          tag.attr("scope", "row");
        }
      }
      case SECTION_HEADER -> tag.attr("scope", "rowgroup");
      case DATA, CORNER_HEADER -> {}
    }
    if (explicitHeaders) {
      var headers =
          grid.headers(anchor).stream()
              .map(header -> references.computeIfAbsent(header, _ -> ElementRef.anonymous()))
              .toArray(ElementRef[]::new);
      if (headers.length > 0) {
        tag.idRef("headers", headers);
      }
    }
    if (stackBelow != null && cell.kind() == Kind.DATA) {
      var label = grid.cardLabel(anchor);
      if (!label.isEmpty()) {
        tag.child(
            Elements.span().attr("class", "table-cell-label").ariaHidden(true).text(label + ": "));
      }
    }
    var key = anchor.row() == 0 ? sortKeys.get(anchor.column()) : null;
    if (key == null) {
      return tag.child(cell.content());
    }
    var current = orderOn(key);
    if (current != null) {
      tag.ariaSort(current.descending() ? AriaSort.DESCENDING : AriaSort.ASCENDING);
    }
    var control = controls.get(anchor.column());
    if (control != null) {
      return tag.boolAttr("data-sort").child(control);
    }
    return tag.child(current == null ? cell.content() : marked(cell.content(), current));
  }
}
