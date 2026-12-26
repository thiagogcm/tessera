package dev.nthings.site.ui;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.px;
import static dev.nthings.tessera.css.CssLength.rem;

import dev.nthings.site.design.Look;
import dev.nthings.site.examples.Card;
import dev.nthings.tessera.components.Heading;
import dev.nthings.tessera.components.Link;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.*;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.DocumentScope;
import dev.nthings.tessera.document.PageScript;
import java.util.List;

/// The public types of a project, package by package. Each one opens to its declaration, what it
/// has to do with other pages and types, and its members.
public record Types(List<Group> groups) implements DocumentScope {
  private static final PageScript FILTER =
      PageScript.fromResource("type-filter", Types.class, "/dev/nthings/site/scripts/types.js");

  /// One package. `title` is short, and `name` and `module` are what an import and a `requires`
  /// need.
  public record Group(
      String title, String name, String module, List<Card.Text> about, List<Row> rows) {}

  /// One type. A link to `ref` opens it.
  public record Row(
      ElementRef ref, String name, Card card, List<Relation> relations, List<Card> members) {}

  /// Links to what `label` says, such as the types that a sealed one permits.
  public record Relation(String label, List<Link> links) {}

  private static final Container FRAME = Container.named("types", Container.Type.INLINE_SIZE);

  @Override
  public String scopeName() {
    return "types";
  }

  @Override
  public void configureScope(ScopeStyle scope) {
    scope
        .root(s -> s.container(FRAME))
        .select(
            ":scope .filter:not([hidden])",
            s ->
                s.flex()
                    .itemsCenter()
                    .flexWrap()
                    .gap(rem(0.75))
                    .mb(rem(1.5))
                    .typography(Look.LABEL))
        .select(
            ":scope input",
            s ->
                s.minInlineSize(px(0))
                    .inlineSize(CssLength.pct(100))
                    .border(Border.solid(px(2), Look.RULE))
                    .fontSize(rem(1))
                    .py(rem(0.75))
                    .px(rem(1))
                    .bg(Tokens.SURFACE_CARD)
                    .textColor(Tokens.TEXT_PRIMARY))
        .select(
            ":scope .filter button",
            s -> s.styles(Look.button()).py(rem(0.375)).px(rem(0.75)).bg(Tokens.SURFACE_CARD))
        .select(":scope .filter [role=status]", s -> s.me(CssLength.auto()).tabularNums())
        .select(":scope .permalink", s -> s.inlineBlock().mt(rem(0.75)).typography(Look.LABEL))
        .select(
            ":scope li.match",
            s ->
                s.bg(Tokens.SURFACE_SUBTLE)
                    .ps(rem(0.625))
                    .borderInlineStart(Border.solid(px(3), Look.SIGNAL_LINE)))
        .select(
            ":scope h2",
            s ->
                s.pt(rem(0.75))
                    .mb(rem(0.375))
                    .overflowWrapAnywhere()
                    .borderBlockStart(Border.solid(px(3), Look.RULE))
                    .fontSize(rem(1.625)))
        .select(":scope section + section", s -> s.mt(rem(3)))
        .select(":scope section > p", s -> s.textColor(Tokens.TEXT_MUTED).textWrap(TextWrap.PRETTY))
        .select(":scope section > .from", s -> s.fontSize(Tokens.FONT_SIZE_XS).mb(rem(1)))
        .select(":scope code", s -> s.fontFamily(Tokens.FONT_MONO).overflowWrapAnywhere())
        .select(":scope :is(p,.about) code", s -> s.fontSize(CssLength.em(0.85)))
        .select(":scope details", s -> s.borderBlockStart(Border.hairline(Tokens.BORDER_SUBTLE)))
        .select(
            ":scope details:last-child",
            s -> s.borderBlockEnd(Border.hairline(Tokens.BORDER_SUBTLE)))
        .select(
            ":scope summary",
            s ->
                s.grid()
                    .gridColumns(TrackList.of(GridTrack.flexible(), rem(5)))
                    .colGap(rem(1.5))
                    .relative()
                    .ps(rem(1.375))
                    .py(rem(0.5625))
                    .listStyleNone()
                    .fontSize(Tokens.FONT_SIZE_SM)
                    .lineHeight(1.45)
                    .cursor(Cursor.POINTER)
                    .on(State.HOVER, h -> h.bg(Tokens.SURFACE_SUBTLE)))
        // A type is a via on the drawing, which lights up when it opens.
        .select(
            ":scope summary::before",
            s ->
                s.content(CssContent.empty())
                    .absolute()
                    .insetBlockStart(rem(0.875))
                    .insetInlineStart(rem(0.25))
                    .inlineSize(rem(0.625))
                    .blockSize(rem(0.625))
                    .rounded(CssLength.pct(50))
                    .border(Border.solid(px(2), Look.TRACE)))
        .select(
            ":scope details[open] > summary::before",
            s -> s.bg(Look.SIGNAL).borderColor(Look.SIGNAL_INK))
        .select(
            ":scope summary .name",
            s -> s.fontSize(rem(0.8125)).fontWeight(640).textColor(Tokens.TEXT_PRIMARY))
        .select(
            ":scope summary .kind",
            s ->
                s.typography(Look.LABEL)
                    .fontSize(Tokens.FONT_SIZE_XS)
                    .textColor(Tokens.TEXT_MUTED)
                    .textAlign(TextAlign.END))
        .select(":scope summary .about", s -> s.textColor(Tokens.TEXT_MUTED).colSpan(2))
        .select(
            ":scope .open",
            s -> s.ps(rem(1.375)).pt(rem(0.375)).pb(rem(1.5)).scrollMarginBlockStart(rem(10)))
        .select(
            ":scope .declaration",
            s ->
                s.block()
                    .p(rem(0.875))
                    .bg(Tokens.SURFACE_CARD)
                    .border(Border.hairline(Tokens.BORDER_SUBTLE))
                    .borderInlineStart(Border.solid(px(3), Look.SIGNAL_LINE))
                    .fontSize(rem(0.8125))
                    .lineHeight(1.55))
        .select(":scope dl", s -> s.mt(rem(0.75)).fontSize(Tokens.FONT_SIZE_SM))
        .select(
            ":scope dl > div",
            s ->
                s.grid()
                    .gridColumns(TrackList.of(GridTrack.flexible()))
                    .colGap(rem(1))
                    .rowGap(rem(0.125))
                    .py(rem(0.3125)))
        .select(":scope dt", s -> s.typography(Look.LABEL).textColor(Tokens.TEXT_MUTED))
        .select(":scope dd", s -> s.flex().flexWrap().colGap(rem(1)).rowGap(rem(0.125)))
        .select(
            ":scope ul",
            s -> s.listStyleNone().mt(rem(0.75)).borderBlockStart(Border.solid(px(2), Look.RULE)))
        .select(
            ":scope li",
            s ->
                s.py(rem(0.5))
                    .borderBlockEnd(Border.hairline(Tokens.BORDER_SUBTLE))
                    .fontSize(rem(0.8125))
                    .lineHeight(1.5))
        .select(
            ":scope li a",
            s ->
                s.textDecorationNone()
                    .on(State.HOVER, h -> h.underline(UnderlineStyle.SOLID, Look.TRACE)))
        .select(
            ":scope li p",
            s ->
                s.fontSize(Tokens.FONT_SIZE_SM)
                    .textColor(Tokens.TEXT_MUTED)
                    .textWrap(TextWrap.PRETTY))
        .on(
            FRAME.atLeast(rem(40)),
            wide ->
                wide.select(
                    ":scope dl > div",
                    s -> s.gridColumns(TrackList.of(rem(8), GridTrack.flexible()))));
  }

  @Override
  public DocumentElement expand(DocumentContext context) {
    context.contributeScript(FILTER);
    var filter =
        div(
                input(InputType.SEARCH)
                    .ariaLabel("Filter public types")
                    .attr("placeholder", "Type, package or member")
                    .attr("spellcheck", "false")
                    .attr("autocomplete", "off"),
                span().role(Role.STATUS),
                button("Clear filter").attr("type", "button"))
            .attr("class", "filter")
            .boolAttr("hidden")
            .boolAttr("data-search-ignore");
    return DocumentElement.of(
        div(filter).boolAttr("data-types").children(groups.stream().map(Types::group)));
  }

  private static TagElement group(Group group) {
    var target = ElementRef.page(group.name());
    var section = section(Heading.of(2, group.title()).id(target).outline(target));
    if (!group.about().isEmpty()) {
      section.child(p(Symbols.sentence(group.about())));
    }
    return section
        .child(
            p(code(group.name()), text(" in the module "), code(group.module()))
                .attr("class", "from"))
        .children(group.rows().stream().map(Types::row));
  }

  private static TagElement row(Row row) {
    var card = row.card();
    var summary =
        summary(
            code(row.name()).attr("class", "name"),
            text(" "),
            span(card.kind()).attr("class", "kind"));
    if (!card.about().isEmpty()) {
      summary.child(text(" ")).child(span(Symbols.sentence(card.about())).attr("class", "about"));
    }
    var open =
        div(div(new Signature(card.signature())).attr("class", "declaration"))
            .id(row.ref())
            .attr("class", "open");
    if (!row.relations().isEmpty()) {
      open.child(
          dl().children(
                  row.relations().stream()
                      .map(relation ->
                          div(
                              dt(relation.label()),
                              dd().children(
                                      relation.links().stream()
                                          .map(link -> a(link.href(), link.label())))))));
    }
    if (!row.members().isEmpty()) {
      open.child(ul().children(row.members().stream().map(Types::member)));
    }
    open.child(
        a(row.ref(), "Link to " + row.name())
            .attr("class", "permalink")
            .boolAttr("data-search-ignore"));
    return details(summary, open);
  }

  private static TagElement member(Card member) {
    var signature = new Signature(member.signature());
    var reference = member.reference();
    var item = li(reference == null ? signature : a(reference.url()).child(signature));
    return member.about().isEmpty() ? item : item.child(p(Symbols.sentence(member.about())));
  }
}
