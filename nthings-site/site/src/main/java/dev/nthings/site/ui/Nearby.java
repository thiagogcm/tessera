package dev.nthings.site.ui;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.rem;
import static dev.nthings.tessera.css.CssLength.zero;

import dev.nthings.site.design.Look;
import dev.nthings.site.lab.search.Related;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Scope;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.*;
import java.util.List;

/// Sections of other pages that a reader of this one may want, with the words both are about.
public record Nearby(List<Related> sections) implements Scope {
  private static final ElementRef LABEL = ElementRef.scoped("label");

  @Override
  public String scopeName() {
    return "nearby";
  }

  @Override
  public void configureScope(ScopeStyle scope) {
    scope
        .root(s -> s.mt(rem(4)))
        .select(
            ":scope .label",
            s -> s.typography(Look.LABEL).fontWeight(660).textColor(Tokens.TEXT_PRIMARY))
        .select(
            ":scope ul",
            s ->
                s.listStyleNone()
                    .mt(rem(0.75))
                    .borderBlockStart(Border.hairline(Tokens.BORDER_SUBTLE)))
        .select(
            ":scope li",
            s ->
                s.relative()
                    .flex()
                    .flexWrap()
                    .itemsBaseline()
                    .colGap(rem(0.75))
                    .rowGap(rem(0.125))
                    .py(rem(0.75)))
        .select(":scope li + li", s -> s.borderBlockStart(Border.hairline(Tokens.BORDER_SUBTLE)))
        .select(
            ":scope a", s -> s.fontWeight(660).textColor(Tokens.TEXT_PRIMARY).textDecorationNone())
        // The whole row leads to the section.
        .select(":scope a::after", s -> s.content(CssContent.empty()).absolute().inset(zero()))
        .select(":scope li:hover a", s -> s.underline(UnderlineStyle.SOLID, Look.TRACE))
        .select(":scope .place", s -> s.typography(Look.LABEL).textColor(Tokens.TEXT_MUTED))
        .select(
            ":scope .why",
            s ->
                s.typography(Look.LABEL)
                    .inlineSize(CssLength.pct(100))
                    .textColor(Tokens.TEXT_MUTED));
  }

  @Override
  public TagElement expand(ViewContext context) {
    var rows = ul();
    for (var related : sections) {
      var section = related.section();
      var row = li(a(section.url(), section.title()));
      if (!section.title().equals(related.page())) {
        row.children(text(" "), span("in " + related.page()).attr("class", "place"));
      }
      rows.child(row.child(p("Both mention " + list(related.words())).attr("class", "why")));
    }
    return nav(p("Related sections").id(LABEL).attr("class", "label"), rows)
        .ariaLabelledBy(LABEL)
        .boolAttr("data-search-ignore");
  }

  private static String list(List<String> words) {
    return words.size() < 2
        ? String.join("", words)
        : String.join(", ", words.subList(0, words.size() - 1)) + " and " + words.getLast();
  }
}
