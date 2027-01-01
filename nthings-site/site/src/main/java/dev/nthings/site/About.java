package dev.nthings.site;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

import module dev.nthings.tessera.compiler;
import module dev.nthings.tessera.markdown;

import dev.nthings.site.content.MarkdownSource;
import dev.nthings.site.ui.Article;
import dev.nthings.site.ui.Reading;
import dev.nthings.site.ui.Shell;

/// The page about the author, written in Markdown.
final class About {
  private About() {}

  static SiteRoute route(MarkdownSource source) {
    var title =
        hgroup(
            h1("Thiago Moura").fontSize(rem(3)),
            p(a(Shell.GITHUB, "GitHub"), text(" · "), a(Shell.LINKEDIN, "LinkedIn"))
                .mt(rem(0.5))
                .fontSize(rem(1.25))
                .textColor(Tokens.TEXT_MUTED));
    var body = new Article(source.render(Markdown.of().withHeadingPermalinks()));
    var description =
        "Software engineer in Belo Horizonte, Brazil: platform engineering, product thinking and practical AI.";
    return SiteRoute.of("/about/", "About", new Reading(title, null, body, null))
        .withDescription(description)
        .withGroup("Pages");
  }
}
