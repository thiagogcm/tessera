package dev.nthings.tessera.starlight;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.blockquote;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.core.Elements.h2;
import static dev.nthings.tessera.core.Elements.li;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.core.Elements.span;
import static dev.nthings.tessera.core.Elements.ul;

import dev.nthings.tessera.components.Image;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.TextWrap;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.components.HeroImage;
import java.util.List;

/// Splash homepage: hero, feature cards, logo wall, testimonials, and Astro footer.
final class StarlightHome {

  record Avatar(String file, String name, String handle, String href, String... quotes) {}

  record Logo(String file, String name) {}

  static final List<Logo> LOGOS =
      List.of(
          new Logo("openai.svg", "OpenAI"),
          new Logo("github.svg", "GitHub"),
          new Logo("netlify.svg", "Netlify"),
          new Logo("aws.svg", "AWS"),
          new Logo("microsoft.svg", "Microsoft"),
          new Logo("wp-engine.svg", "WP Engine"),
          new Logo("sentry.svg", "Sentry"),
          new Logo("roblox.svg", "Roblox"),
          new Logo("warp.svg", "Warp"),
          new Logo("alibaba.svg", "Alibaba"),
          new Logo("system76.svg", "System76"),
          new Logo("framework.svg", "Framework"),
          new Logo("stackblitz.svg", "StackBlitz"),
          new Logo("crowdin.svg", "Crowdin"),
          new Logo("bentley.svg", "Bentley"),
          new Logo("zulip.svg", "Zulip"),
          new Logo("honeybadger.svg", "Honeybadger"),
          new Logo("freecodecamp.svg", "freeCodeCamp"),
          new Logo("biome.svg", "Biome"),
          new Logo("knip.svg", "Knip"),
          new Logo("bombshell.svg", "Bombshell"),
          new Logo("stylelint.svg", "Stylelint"));

  static final List<Avatar> AVATARS =
      List.of(
          new Avatar(
              "rachelnabors.webp",
              "Rachel",
              "@rachelnabors",
              "https://twitter.com/astrodotbuild/status/1724934718745915558",
              "The Astro team have EVOLVED how docs can be done and you can get it all out of the box with their Starlight project."),
          new Avatar(
              "flaviocopes.webp",
              "Flavio",
              "@flaviocopes",
              "https://twitter.com/flaviocopes/status/1738237658717905108",
              "Astro’s official starter kit Starlight is a truly incredible tool for building a documentation website"),
          new Avatar(
              "sulco.webp",
              "Tomek",
              "@sulco",
              "https://twitter.com/sulco/status/1735610348730802342",
              "Starlight is our go-to example of a great DX: the speed, convenience, and attention to details is inspiring. It takes care of the tech and the looks, so you can focus on your content 👏",
              "StackBlitz team absolutely loves it!"),
          new Avatar(
              "rmeetsh.webp",
              "Roberto",
              "@RmeetsH",
              "https://twitter.com/RmeetsH/status/1735783992018760090",
              "Starlight has been a game-changer for me, allowing me to focus on content creation.",
              "Its intuitive design not only streamlines my workflow but also reduces onboarding time for open-source developers."),
          new Avatar(
              "jhooks.webp",
              "Joel",
              "@jhooks",
              "https://twitter.com/jhooks/status/1727405160547418405",
              "Spent some more time with Starlight for the Course Builder docs and it’s been great so far. Lots of nice touches and can focus on writing in Markdown and not fiddling with the site."),
          new Avatar(
              "rick-viscomi.webp",
              "Rick",
              "@rick_viscomi",
              "https://twitter.com/rick_viscomi/status/1665867447910510593",
              "Started playing with Starlight. Gotta say I’m very impressed with the performance out of the box.",
              "💯💯💯💯"),
          new Avatar(
              "beaussan.webp",
              "Nicolas",
              "@beaussan",
              "https://twitter.com/beaussan/status/1735625189583466893",
              "Starlight is the best way to get started with documentation, between the power and speed of Astro, and the tooling from Starlight, it’s a match in heaven.",
              "It has been my go to for a while now, and I keep on loving it!"),
          new Avatar(
              "sylwia-vargas.webp",
              "Sylwia",
              "@SylwiaVargas",
              "https://x.com/SylwiaVargas/status/1726556825741578286",
              "I used Starlight in my last job and loved it. Great components, intuitive design, and super-responsive community (whenever anyone needed something, they’d ship it soonish or tell you a workaround). Very pleasant experience."),
          new Avatar(
              "loucyx.webp",
              "Lou Cyx",
              "@loucyx",
              "https://elk.zone/m.webtoo.ls/@loucyx@mastodon.social/111587380021362284",
              "The docs on my monorepo site look better than ever thanks to Starlight. It’s extremely easy to use without losing all the power of Astro. Thank you for working on it!"),
          new Avatar(
              "bowtiedwebreapr.webp",
              "BowTiedWebReaper",
              "@BowTiedWebReapr",
              "https://twitter.com/BowTiedWebReapr/status/1735633399501697517",
              "Starlight is my go-to tool for documentation. It made it super easy to add docs to my existing Astro product website, vs needing a subdomain to use with another tool."),
          new Avatar(
              "j-everhart383.webp",
              "Jeff",
              "@J_Everhart383",
              "https://twitter.com/J_Everhart383/status/1691900590048292908",
              "I’ve been rebuilding the WPEngine Atlas Platform docs. Trust me when I say Starlight has everything you need to make an A+ docs platform 🙌"),
          new Avatar(
              "solelychloe.webp",
              "Chloe",
              "@solelychloe",
              "https://twitter.com/solelychloe/status/1695115277602628082",
              "Give Starlight a try!",
              "I use it for a few of my sites and it’s great."));

  private StarlightHome() {}

  static DocumentContent body() {
    return DocumentElement.of(
            div()
                .attr("class", "starlight-home")
                .flex()
                .flexCol()
                .gap(CssLength.rem(4))
                .px(CssLength.rem(1.5))
                .py(CssLength.rem(2)))
        .child(hero())
        .child(features())
        .child(logoWall())
        .child(testimonials())
        .child(astroFooter());
  }

  private static DocumentContent hero() {
    var image =
        HeroImage.of(
            Image.of(StarlightAssets.HERO, "")
                .dimensions(400, 400)
                .element(img -> img.role(Role.PRESENTATION).attr("class", "hero-star")));
    var copy =
        div()
            .flex()
            .flexCol()
            .gap(CssLength.rem(1.25))
            .child(
                h1().attr("class", "hero-title")
                    .fontWeight(600)
                    .lineHeight(1.2)
                    .textWrap(TextWrap.BALANCE)
                    .text("Make your docs shine with Starlight"))
            .child(
                p().attr("class", "hero-tagline")
                    .textColor(Tokens.TEXT_MUTED)
                    .fontSize(CssLength.rem(1.25))
                    .text(
                        "Everything you need to build a stellar documentation website. Fast, accessible, and easy-to-use."))
            .child(
                div()
                    .flex()
                    .flexWrap()
                    .itemsCenter()
                    .gap(CssLength.rem(1))
                    .child(
                        a("/getting-started/")
                            .attr("class", "hero-cta")
                            .child(span("Get started"))
                            .child(StarlightIcons.arrowRight()))
                    .child(
                        a("https://github.com/withastro/starlight")
                            .attr("class", "hero-github")
                            .child(span("View on GitHub"))
                            .child(StarlightIcons.external())));
    return DocumentElement.of(div().attr("class", "hero").child(copy)).child(image);
  }

  private static DocumentContent features() {
    return DocumentElement.of(div().attr("class", "feature-grid"))
        .child(
            feature(
                "open-book",
                "feature-icon-gold",
                "Documentation that delights",
                "Includes: Site navigation, search, internationalization, SEO, easy-to-read typography, code highlighting, dark mode and more."))
        .child(
            feature(
                "rocket",
                "feature-icon-purple",
                "Powered by Astro",
                "Leverage the full power and performance of Astro. Extend Starlight with your favorite Astro integrations and libraries."))
        .child(
            feature(
                "document",
                "feature-icon-green",
                "Markdown, Markdoc, and MDX",
                "Bring your favorite markup language. Starlight gives you built-in frontmatter validation with TypeScript type-safety."))
        .child(
            feature(
                "puzzle",
                "feature-icon-blue",
                "Bring your own UI components",
                "Starlight ships as a framework-agnostic, complete docs solution. Extend with React, Vue, Svelte, Solid, and more."));
  }

  private static DocumentContent feature(String icon, String tone, String title, String body) {
    return DocumentElement.of(
            Elements.article()
                .attr("class", "feature-card")
                .bg(Tokens.SURFACE_CARD)
                .border(Border.hairline(Tokens.BORDER_SUBTLE)))
        .child(
            DocumentElement.of(p().attr("class", "feature-title"))
                .child(
                    DocumentElement.of(span().attr("class", "feature-icon " + tone))
                        .child(StarlightAssets.svg("assets/icons/" + icon + ".svg")))
                .child(span(title)))
        .child(p(body).textColor(Tokens.TEXT_MUTED));
  }

  private static DocumentContent logoWall() {
    var list = DocumentElement.of(ul().attr("class", "logo-grid").role(Role.LIST));
    for (var logo : LOGOS) {
      list.child(
          DocumentElement.of(li().attr("class", "logo-item"))
              .child(StarlightAssets.svg("assets/logos/" + logo.file()))
              .child(span(logo.name()).visuallyHidden()));
    }
    return DocumentElement.of(
            div()
                .attr("class", "logo-wall")
                .child(
                    h2("Trusted by teams, big and small")
                        .attr("class", "section-title")
                        .fontWeight(600)))
        .child(list);
  }

  private static TagElement testimonials() {
    var grid = ul().attr("class", "testimonial-grid").role(Role.LIST);
    for (var person : AVATARS) {
      var quote = blockquote().attr("class", "quote").attr("cite", person.href());
      for (var line : person.quotes()) {
        quote.child(p(line));
      }
      grid.child(
          li().attr("class", "testimonial")
              .child(quote)
              .child(
                  div()
                      .attr("class", "testimonial-footer")
                      .child(
                          Image.of("/assets/avatars/" + person.file(), "")
                              .dimensions(96, 96)
                              .element(
                                  img ->
                                      img.role(Role.PRESENTATION)
                                          .attr("class", "avatar")
                                          .inlineSize(CssLength.rem(3.5))
                                          .blockSize(CssLength.rem(3.5))))
                      .child(
                          div()
                              .child(p(person.name()).attr("class", "person-name").fontWeight(600))
                              .child(
                                  a(person.href())
                                      .attr("class", "person-handle")
                                      .text(person.handle())))));
    }
    return div()
        .attr("class", "testimonials")
        .child(h2("What people are saying").attr("class", "section-title").fontWeight(600))
        .child(grid);
  }

  private static DocumentContent astroFooter() {
    return DocumentElement.of(Elements.article().attr("class", "astro-credit"))
        .child(Elements.small("Brought to you by").attr("class", "astro-kicker"))
        .child(
            DocumentElement.of(span().attr("class", "astro-wordmark"))
                .child(span("Astro").visuallyHidden())
                .child(StarlightAssets.svg("assets/astro-wordmark.svg")))
        .child(
            p(
                "Astro is the all-in-one web framework designed for speed. Pull your content from anywhere and deploy everywhere, all powered by your favorite UI components and libraries."))
        .child(a("https://astro.build/").text("Learn about Astro"));
  }
}
