package dev.nthings.tessera.document.components;

import static dev.nthings.tessera.core.Elements.aside;
import static dev.nthings.tessera.core.Elements.div;

import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.Element;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.Container;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.GridPlacement;
import dev.nthings.tessera.css.GridTrack;
import dev.nthings.tessera.css.Media;
import dev.nthings.tessera.css.Overflow;
import dev.nthings.tessera.css.ScopeStyle;
import dev.nthings.tessera.css.ScrollAxis;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.TrackList;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.DocumentScope;
import dev.nthings.tessera.foundation.FluentBuilder;
import dev.nthings.tessera.internal.components.LongForm;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/// Two-column documentation layout: sections on the left and, on the right, a sticky
/// [TableOfContents] listing every heading on the page. In a container narrower than 48rem, the
/// table of contents stacks above the sections. Headings and text, such as a Markdown body, look as
/// in [dev.nthings.tessera.components.Prose].
///
/// An outline taller than the window scrolls in a box of its own. Beside the sections, it follows
/// the reader to the section in view, except while the pointer or the keyboard focus is in it.
///
/// A table that needs more room than a line of text takes the free space beside the text, when it
/// stands in the layout itself, in a plain `<section>`, or in a `Section` without a card around it.
/// A table with [dev.nthings.tessera.components.DataTable#stackBelow] keeps to the width of the
/// text, since its own width decides how it looks.
///
/// The table of contents is collected from the document, so the layout is document content. Create
/// one with [#of(Content...)] and add more sections as children; they keep their page-level ids, so
/// links to them do not depend on the layout.
///
/// Without a [#scopeId(String)], the compiler numbers instances `doc-layout-<n>`.
public final class DocLayout extends BuiltinDocumentComponent implements FluentBuilder<DocLayout> {

  private static final Container LAYOUT = Container.unnamed(Container.Type.INLINE_SIZE);

  private static final String ASIDE = ":scope > .doc-grid > aside";

  /// The column that holds the sections.
  private static final String COLUMN = ":scope > .doc-grid > .doc-prose-col";

  private static final CssLength RAIL = CssLength.rem(15);

  /// Where the outline stays in the window, below a page header.
  private static final CssLength RAIL_TOP = CssLength.rem(6.75);

  /// The scrolling boxes of tables whose start edge is that of the column. One attribute of
  /// specificity outranks the size that a table gives itself, but not its refinements.
  private static final String TABLES =
      Stream.of(
              COLUMN,
              COLUMN + " > section:not([class], [data-scope])",
              COLUMN + " > section:is([data-surface=ghost], [data-surface=flat]) > div")
          .map(parent ->
              ":where("
                  + parent
                  + ") > :where([data-scope^=\"data-table-\"], div:has(> table))[tabindex]")
          .collect(Collectors.joining(", "));

  private @Nullable String id;
  private final List<Element> sections = new ArrayList<>();
  private TableOfContents outline = TableOfContents.of("On this page");

  private DocLayout() {}

  /// Creates a layout around `sections`.
  public static DocLayout of(Content... sections) {
    return new DocLayout().children(sections);
  }

  @Override
  public DocLayout self() {
    return this;
  }

  /// Names this instance in the enclosing id scope.
  public DocLayout scopeId(String id) {
    this.id = id;
    return this;
  }

  /// Adds `section` after the existing sections.
  public DocLayout child(Content section) {
    sections.add(section.intoElement());
    return this;
  }

  /// Adds each section in order.
  public DocLayout children(Content... sections) {
    return children(List.of(sections));
  }

  /// Adds each section in iteration order.
  public DocLayout children(Collection<? extends Content> sections) {
    sections.forEach(this::child);
    return this;
  }

  /// Adds each section from `stream` in order. The stream is consumed.
  public DocLayout children(Stream<? extends Content> stream) {
    stream.sequential().forEachOrdered(this::child);
    return this;
  }

  /// Uses this outline in the sidebar. The default lists every collected heading under `On this
  /// page`. Configure the outline directly to change its title, levels or styles.
  public DocLayout tableOfContents(TableOfContents outline) {
    this.outline = Objects.requireNonNull(outline);
    return this;
  }

  @Override
  Content expand(DocumentContext context) {
    return new LayoutScope(id, List.copyOf(sections), outline);
  }

  private record LayoutScope(
      @Nullable String scopeId, List<Element> sections, TableOfContents outline)
      implements DocumentScope {

    @Override
    public String scopeName() {
      return "doc-layout";
    }

    @Override
    public void configureScope(ScopeStyle scope) {
      scope
          .root(s -> s.container(LAYOUT))
          .select(
              ":scope > .doc-grid",
              s -> s.grid().gridColumns(TrackList.of(GridTrack.flexible())).gap(Tokens.SPACE_6))
          .select(
              ASIDE,
              s ->
                  s.gridRow(GridPlacement.at(1))
                      .maxBlockSize(CssLength.dvh(40))
                      .overflow(Overflow.AUTO)
                      .scrollbarColor(Tokens.BORDER_SUBTLE, CssColor.transparent())
                      .bg(Tokens.SURFACE_CARD)
                      .border(Border.hairline(Tokens.BORDER_SUBTLE))
                      .rounded(Tokens.RADIUS_LG)
                      .p(Tokens.SPACE_3))
          .select(
              COLUMN,
              s ->
                  s.styles(LongForm.COLUMN)
                      .gridRow(GridPlacement.at(2))
                      .minInlineSize(CssLength.px(0)))
          .styles(column -> LongForm.flow(COLUMN, column::select))
          .on(
              LAYOUT.atLeast(CssLength.rem(48)),
              c ->
                  c.select(
                          ":scope > .doc-grid",
                          s ->
                              s.gridColumns(TrackList.of(GridTrack.flexible(), RAIL))
                                  .itemsStart()
                                  .gap(Tokens.SPACE_10))
                      .select(
                          COLUMN,
                          s -> s.gridColumn(GridPlacement.at(1)).gridRow(GridPlacement.at(1)))
                      .select(
                          TABLES,
                          s ->
                              s.inlineSizeMinContent()
                                  .minInlineSize(CssLength.pct(100))
                                  .maxInlineSize(
                                      CssLength.cqi(100).minus(RAIL).minus(Tokens.SPACE_10)))
                      .select(
                          ASIDE,
                          s ->
                              s.gridColumn(GridPlacement.at(2))
                                  .sticky()
                                  .insetBlockStart(RAIL_TOP)
                                  .maxBlockSize(
                                      CssLength.dvh(100).minus(RAIL_TOP).minus(Tokens.SPACE_4))
                                  .bg(CssColor.transparent())
                                  .border(Border.none())
                                  .p(CssLength.px(0)))
                      // The current link is the only snap target, so the browser brings it back to
                      // the center whenever it changes.
                      .select(
                          ASIDE + ":not(:hover, :has(:focus-visible))",
                          s -> s.scrollSnapMandatory(ScrollAxis.BLOCK)))
          .on(Media.PRINT, paper -> LongForm.print(COLUMN, paper::select))
          // Paper has no rail: the outline stays above sections that may be wider than their
          // column.
          .on(
              Media.PRINT,
              c ->
                  c.select(
                          ":scope > .doc-grid",
                          s -> s.gridColumns(TrackList.of(GridTrack.flexible())))
                      .select(COLUMN, s -> s.gridRow(GridPlacement.at(2)))
                      .select(
                          ASIDE,
                          s ->
                              s.gridColumn(GridPlacement.at(1))
                                  .maxBlockSize(CssLength.pct(100))
                                  .overflow(Overflow.VISIBLE)
                                  .relative()
                                  .insetBlockStart(CssLength.px(0))));
    }

    @Override
    public TagElement expand(DocumentContext context) {
      return div(
          div(div().attr("class", "doc-prose-col").children(sections), aside(outline))
              .attr("class", "doc-grid"));
    }
  }
}
