package dev.nthings.site.ui;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

import module dev.nthings.tessera.compiler;
import module java.base;

import dev.nthings.site.design.Look;

/// Linked summaries for the writing and project indexes.
public record Listing(List<Entry> entries) implements Scope {

  public record Entry(String title, String description, String path, String first, String second) {}

  private static final Container FRAME = Container.named("listing", Container.Type.INLINE_SIZE);

  /// The opening of a page over its content, in the page's column.
  public record Page(Content opening, Content content) implements Scope {
    @Override
    public String scopeName() {
      return "plain-page";
    }

    @Override
    public void configureScope(ScopeStyle scope) {
      scope
          .root(s -> s.styles(Look.gutter()).pt(fluid(rem(2), dvw(6), rem(5))))
          .select(":scope > div", s -> s.styles(Look.column()).maxInlineSize(rem(74)))
          .select(":scope > div > hgroup", s -> s.maxInlineSize(rem(46)).mb(rem(2.5)));
    }

    @Override
    public TagElement expand(ViewContext context) {
      return div(div(opening, content));
    }
  }

  @Override
  public String scopeName() {
    return "listing";
  }

  @Override
  public void configureScope(ScopeStyle scope) {
    scope
        .root(s -> s.container(FRAME))
        .select(":scope > ul", s -> s.listStyleNone().grid().gap(rem(0.875)))
        .select(
            ":scope li",
            s ->
                s.relative()
                    .grid()
                    .gap(rem(1))
                    .p(fluid(rem(1), dvw(2.25), rem(2)))
                    .rounded(Tokens.RADIUS_XL)
                    .border(Border.hairline(Tokens.BORDER_SUBTLE)))
        .select(":scope h2.name", s -> s.fontSize(rem(1.375)).pe(rem(2)))
        .select(
            ":scope li > svg",
            s ->
                s.absolute()
                    .insetBlockStart(rem(1.2))
                    .insetInlineEnd(rem(1.2))
                    .textColor(Tokens.TEXT_MUTED)
                    .pointerEventsNone())
        .select(":scope .name a", s -> s.textColor(Tokens.TEXT_PRIMARY).textDecorationNone())
        .select(
            ":scope .name a::after", s -> s.content(CssContent.empty()).absolute().inset(zero()))
        .select(":scope li:is(:hover,:focus-within) .name a", s -> s.textColor(Tokens.ACCENT_TEXT))
        .select(
            ":scope .summary p",
            s ->
                s.mt(rem(.45))
                    .textColor(Tokens.TEXT_MUTED)
                    .textWrap(TextWrap.PRETTY)
                    .maxInlineSize(rem(43)))
        .select(
            ":scope .facts",
            s ->
                s.typography(Look.LABEL)
                    .flex()
                    .flexWrap()
                    .colGap(rem(1))
                    .textColor(Tokens.TEXT_MUTED))
        .on(
            FRAME.atLeast(rem(52)),
            wide ->
                wide.select(
                        ":scope li",
                        s ->
                            s.gridColumns(TrackList.of(GridTrack.flexible(), rem(13), rem(1.5)))
                                .colGap(rem(2))
                                .itemsCenter())
                    .select(":scope li > svg", s -> s.relative().inset(auto()))
                    .select(":scope .facts", s -> s.flexCol().gap(rem(.25))));
  }

  @Override
  public TagElement expand(ViewContext context) {
    var rows = ul();
    for (var entry : entries) {
      var link = a(entry.path(), entry.title());
      rows.child(
          li(
                  div(
                          h2(link).attr("class", "name").transitionKey(Shell.heading(entry.path())),
                          p(entry.description()))
                      .attr("class", "summary"),
                  div(span(entry.first()), span(entry.second()))
                      .attr("class", "facts")
                      .boolAttr("data-search-ignore"),
                  Glyph.OPEN.icon())
              .attr("class", "glass"));
    }
    return div(rows);
  }
}
