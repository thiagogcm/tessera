package dev.nthings.site.ui;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.px;
import static dev.nthings.tessera.css.CssLength.rem;

import dev.nthings.site.content.Project;
import dev.nthings.site.design.Look;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.Scope;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.*;
import java.net.URI;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/// The characteristics table on the first page of a project's datasheet.
public record Facts(List<Fact> facts) implements Scope {
  public record Fact(String label, IntoElement value) {}

  public static Facts of(Project project) {
    var facts = new ArrayList<Fact>();
    if (project.repository() != null) {
      facts.add(new Fact("Source", link(project.repository())));
    }
    if (project.website() != null) {
      facts.add(new Fact("Website", link(project.website())));
    }
    var revision = project.revision();
    if (revision != null) {
      var day = DateTimeFormatter.ofPattern("d MMM uuuu", Locale.ENGLISH).format(revision.date());
      facts.add(
          new Fact(
              "Documented at",
              fragment(
                  a(project.repository() + "/commit/" + revision.commit(), revision.commit()),
                  text(", " + day))));
    }
    if (!project.tags().isEmpty()) {
      facts.add(new Fact("Works with", text(String.join(", ", project.tags()))));
    }
    return new Facts(facts);
  }

  private static TagElement link(URI uri) {
    return a(uri.toString(), uri.getHost() + uri.getPath());
  }

  @Override
  public void configureScope(ScopeStyle scope) {
    scope
        .root(s ->
            s.mt(rem(1.75))
                .borderBlockStart(Border.solid(px(2), Look.RULE))
                .fontSize(Tokens.FONT_SIZE_SM))
        .select(
            ":scope > div",
            s ->
                s.grid()
                    .gridColumns(TrackList.of(rem(8), GridTrack.minmax(px(0), GridTrack.fr(1))))
                    .gap(rem(1))
                    .py(rem(0.4375))
                    .borderBlockEnd(Border.hairline(Tokens.BORDER_SUBTLE)))
        .select(":scope dt", s -> s.styles(Look.label()).textColor(Tokens.TEXT_MUTED))
        .select(":scope dd", s -> s.overflowWrapAnywhere());
  }

  @Override
  public TagElement expand(ViewContext context) {
    return dl().children(facts.stream().map(fact -> div(dt(fact.label()), dd(fact.value()))));
  }
}
