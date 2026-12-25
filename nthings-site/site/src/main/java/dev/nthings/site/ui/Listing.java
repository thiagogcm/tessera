package dev.nthings.site.ui;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.px;
import static dev.nthings.tessera.css.CssLength.rem;
import static dev.nthings.tessera.css.CssLength.zero;

import dev.nthings.site.design.Look;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.Scope;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.*;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// Rows of a table of parts: what it is, one line about it, and two facts. With a `title` it is a
/// section of a page and links to `more`.
public record Listing(
    @Nullable String title,
    @Nullable String more,
    @Nullable String moreLabel,
    CssLength names,
    List<Entry> entries)
    implements Scope {

  public record Entry(String title, String description, String path, String first, String second) {}

  private static final Container FRAME = Container.named("listing", Container.Type.INLINE_SIZE);

  /// The opening of a page over its content, in the page's column.
  public record Page(IntoElement opening, IntoElement content) implements Scope {
    @Override
    public String scopeName() {
      return "plain-page";
    }

    @Override
    public void configureScope(ScopeStyle scope) {
      scope
          .root(s ->
              s.px(CssLength.fluid(rem(1), CssLength.dvw(4), rem(3)))
                  .pt(CssLength.fluid(rem(2), CssLength.dvw(6), rem(5))))
          .select(":scope > div", s -> s.maxInlineSize(Look.PAGE).mx(CssLength.auto()))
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
        .select(
            ":scope > header",
            s -> s.flex().flexWrap().itemsBaseline().justifyBetween().gap(rem(1)).mb(rem(1)))
        .select(":scope > header h2", s -> s.fontSize(rem(1.875)))
        .select(
            ":scope > ul", s -> s.listStyleNone().borderBlockStart(Border.solid(px(3), Look.RULE)))
        .select(
            ":scope li",
            s ->
                s.relative()
                    .grid()
                    .gap(rem(0.375))
                    .py(rem(1.25))
                    .borderBlockEnd(Border.hairline(Tokens.BORDER_SUBTLE)))
        .select(":scope :is(h2,h3).name", s -> s.fontSize(rem(1.375)))
        .select(":scope .name a", s -> s.textColor(Tokens.TEXT_PRIMARY).textDecorationNone())
        .select(
            ":scope .name a::after", s -> s.content(CssContent.empty()).absolute().inset(zero()))
        .select(
            ":scope li:has(a:hover) .name a", s -> s.underline(UnderlineStyle.SOLID, Look.TRACE))
        .select(
            ":scope li > p",
            s -> s.textColor(Tokens.TEXT_MUTED).textWrap(TextWrap.PRETTY).maxInlineSize(rem(44)))
        .select(
            ":scope .facts",
            s ->
                s.styles(Look.label())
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
                            s.gridColumns(
                                    TrackList.of(
                                        GridTrack.minmax(zero(), names),
                                        GridTrack.minmax(zero(), GridTrack.fr(1)),
                                        rem(12)))
                                .colGap(rem(2))
                                .itemsBaseline())
                    .select(":scope .facts", s -> s.flexCol()));
  }

  @Override
  public TagElement expand(ViewContext context) {
    var rows = ul();
    for (var entry : entries) {
      var link = a(entry.path(), entry.title());
      rows.child(
          li(
              (title == null ? h2(link) : h3(link)).attr("class", "name"),
              p(entry.description()),
              div(span(entry.first()), span(entry.second())).attr("class", "facts")));
    }
    if (title == null) {
      return div(rows);
    }
    var heading = header(h2(title));
    if (more != null && moreLabel != null) {
      heading.child(a(more, moreLabel));
    }
    return section(heading, rows);
  }
}
