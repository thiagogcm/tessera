package dev.nthings.site.ui;

import static dev.nthings.tessera.core.Elements.*;

import dev.nthings.site.content.Post;
import dev.nthings.site.design.Look;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Animatable;
import dev.nthings.tessera.css.CssDuration;
import dev.nthings.tessera.css.Easing;
import dev.nthings.tessera.css.ScopeStyle;
import dev.nthings.tessera.css.Transition;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.DocumentScope;
import dev.nthings.tessera.document.PageScript;
import java.util.List;

/// A front door to the live tools. Only their own pages need the browser images.
public record Home(String traces, String documents, String search, List<Post> posts, Pulse activity)
    implements DocumentScope {
  private static final PageScript HISTORY =
      PageScript.fromResource("activity", Home.class, "/dev/nthings/site/scripts/activity.js");
  private static final PageScript SKY =
      PageScript.fromResource("aurora", Home.class, "/dev/nthings/site/scripts/aurora.js");
  private static final ElementRef LABS = ElementRef.page("labs");

  @Override
  public void configureScope(ScopeStyle scope) {
    var glide = Easing.cubicBezier(.2, .72, .26, 1);
    var lift = Transition.of(CssDuration.ms(350), glide, Animatable.TRANSFORM).whenMotionSafe();
    var arrow = Transition.of(CssDuration.ms(420), glide, Animatable.TRANSFORM).whenMotionSafe();
    scope.stylesheet(Shell.css("home"));
    scope
        .select(
            ":scope :is(.lab, .links a, .motion, .latest a)",
            s ->
                s.transition(
                    Transition.controlFeedback(),
                    Transition.of(CssDuration.ms(350), Easing.ease(), Animatable.BOX_SHADOW),
                    lift))
        .select(":scope :is(.lab svg, .links a svg, .latest a svg)", s -> s.transition(arrow));
  }

  @Override
  public DocumentElement expand(DocumentContext context) {
    context.contributeScript(HISTORY);
    context.contributeScript(SKY);
    return DocumentElement.of(div().attr("class", "home"))
        .children(
            new Aurora(),
            introduction(),
            labs(),
            div(
                    writing(),
                    section(
                        header(
                            h2("Project activity"),
                            a("/projects/", text("Projects"), Glyph.NEXT.icon())),
                        div(activity).attr("class", "history")))
                .attr("class", "latest"));
  }

  private static TagElement introduction() {
    return div(
            div(
                p(span("Belo Horizonte, Brazil"), span().attr("data-clock", ""))
                    .attr("class", "location")
                    .boolAttr("data-search-ignore"),
                h1(text("Hi, I’m "), span("Thiago.")),
                p("Software engineer building open‑source tools for Java, cloud infrastructure, and observability.")
                    .attr("class", "intro"),
                div(
                        a("/projects/", text("Explore projects"), Glyph.NEXT.icon())
                            .attr("class", "explore"),
                        a(Shell.GITHUB, Glyph.GITHUB.icon(), text("GitHub"), Glyph.OPEN.icon()))
                    .attr("class", "links")),
            button(Glyph.PAUSE.icon(), Glyph.PLAY.icon())
                .attr("class", "motion")
                .attr("type", "button")
                .ariaLabel("Pause aurora")
                .boolAttr("hidden"))
        .attr("class", "hero");
  }

  private TagElement labs() {
    return section(
            header(h2("Interactive labs"), span("Run Java in your browser")),
            div(
                    card(
                        traces,
                        "tracing",
                        Glyph.TRACE,
                        "Trace explorer",
                        "Follow a checkout through an otlp4j gateway.",
                        signal()),
                    card(
                        documents,
                        "converter",
                        Glyph.FILE,
                        "Document converter",
                        "Turn Confluence pages into Markdown with adf4j.",
                        tree()),
                    card(
                        search,
                        "lucene",
                        Glyph.SEARCH,
                        "Search playground",
                        "See how Apache Lucene ranks search results.",
                        spectrum()))
                .attr("class", "deck"))
        .id(LABS)
        .tabIndex(-1);
  }

  private static TagElement card(
      String href, String theme, Glyph tool, String title, String summary, TagElement art) {
    return a(
            href,
            div(span(tool.icon()), Glyph.OPEN.icon()).attr("class", "cap"),
            h3(title).transitionKey(Shell.heading(href)),
            p(summary),
            art)
        .attr("class", "lab " + theme);
  }

  // Decorative previews use a common coordinate space, independent of card width.
  private static TagElement preview() {
    return Svg.drawing(360, 78)
        .ariaHidden(true)
        .attr("preserveAspectRatio", "none")
        .attr("class", "preview");
  }

  private static TagElement signal() {
    var wave =
        "M-2 63 18 60 35 62 57 54 69 56 81 45 95 49 117 30 129 39 145 37 167 52 181 49 195 55 213 42 226 45 245 28 257 34 282 12 298 23 310 19 331 38 345 30 363 36";
    return preview()
        .children(
            Svg.path(wave + "V80H-2Z").attr("class", "area"),
            Svg.path(wave).attr("class", "line"),
            Svg.circle(282, 12, 4),
            Svg.circle(117, 30, 3));
  }

  private static TagElement tree() {
    var art =
        preview()
            .children(
                Svg.path(
                        "M-5 39H365M41 39C82 39 62 13 105 13H230C278 13 260 39 303 39M85 39C124 39 110 65 147 65H211C253 65 236 39 286 39")
                    .attr("class", "line"));
    for (var point :
        new int[][] {{41, 39}, {105, 13}, {147, 65}, {181, 39}, {230, 13}, {211, 65}, {303, 39}}) {
      art.child(Svg.circle(point[0], point[1], 4));
    }
    return art;
  }

  private static TagElement spectrum() {
    var art = preview();
    int[] scores = {
      5, 8, 12, 16, 10, 15, 21, 14, 32, 19, 26, 18, 22, 14, 17, 11, 9, 22, 17, 33, 29, 36, 47, 39,
      51, 62, 32, 48, 35, 30, 42, 25, 21, 14, 24, 18, 11, 15, 21, 30, 44, 28, 26, 19, 17, 9, 14, 7,
      10, 7, 4
    };
    for (int i = 0; i < scores.length; i++) {
      int h = scores[i];
      art.child(Svg.rect(7 * i + 3, 76 - h, 4, h).attr("rx", "2"));
    }
    return art;
  }

  private TagElement writing() {
    var list = ul();
    posts.stream()
        .limit(3)
        .forEach(post ->
            list.child(
                li(
                    a(
                        post.path(),
                        span(
                            Look.DAY.format(post.date())
                                + "   ·   "
                                + post.minutes()
                                + " min read"),
                        h3(post.title()).transitionKey(Shell.heading(post.path())),
                        Glyph.OPEN.icon()))));
    return section(
        header(h2("Recent writing"), a("/blog/", text("All posts"), Glyph.NEXT.icon())), list);
  }
}
