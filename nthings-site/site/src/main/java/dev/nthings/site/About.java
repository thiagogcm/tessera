package dev.nthings.site;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.rem;

import dev.nthings.site.content.MarkdownSource;
import dev.nthings.site.ui.Article;
import dev.nthings.site.ui.Reading;
import dev.nthings.site.ui.Shell;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.markdown.Markdown;
import dev.nthings.tessera.site.SearchMetadata;
import dev.nthings.tessera.site.SiteRoute;

/// The page about the author, written in Markdown.
final class About {
  private About() {}

  static SiteRoute route(Shell shell, MarkdownSource source) {
    var title =
        hgroup(
            h1("Thiago Moura").fontSize(rem(3)).fontStretch(122).fontWeight(740),
            p(text("Software "), del("stuff"), text(" engineer"))
                .mt(rem(0.5))
                .fontSize(rem(1.25))
                .textColor(Tokens.TEXT_MUTED));
    var body = new Article(source.render(Markdown.of().withHeadingPermalinks()));
    var description =
        "Software engineer in Belo Horizonte, Brazil: platform engineering, product thinking and practical AI.";
    return SiteRoute.of(
            "/about/",
            shell.page("/about/", "About", description, new Reading(title, null, body, null)))
        .withSearch(SearchMetadata.of("About").withCategory("Pages").withDescription(description));
  }
}
