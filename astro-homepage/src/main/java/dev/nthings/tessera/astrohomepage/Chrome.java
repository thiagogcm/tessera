package dev.nthings.tessera.astrohomepage;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.button;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.footer;
import static dev.nthings.tessera.core.Elements.form;
import static dev.nthings.tessera.core.Elements.h2;
import static dev.nthings.tessera.core.Elements.header;
import static dev.nthings.tessera.core.Elements.li;
import static dev.nthings.tessera.core.Elements.nav;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.core.Elements.span;
import static dev.nthings.tessera.core.Elements.ul;

import dev.nthings.tessera.components.Button;
import dev.nthings.tessera.components.Drawer;
import dev.nthings.tessera.components.Dropdown;
import dev.nthings.tessera.core.BuiltinCommand;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.Documents;

/// Header, mobile drawer, and footer chrome shared by the homepage.
final class Chrome {
  private final Ui ui;

  Chrome(Ui ui) {
    this.ui = ui;
  }

  DocumentContent skipLink() {
    return a("#main").attr("class", "skip-link").text("Skip to content");
  }

  DocumentContent siteHeader() {
    var drawer =
        Drawer.of("Menu")
            .scopeId("site-menu")
            .body(
                nav()
                    .ariaLabel("Primary")
                    .children(
                        a("https://astro.build/blog/").text("Blog"),
                        a("https://docs.astro.build/").text("Documentation"),
                        a("https://astro.build/themes/").text("Themes"),
                        a("https://astro.build/integrations/").text("Integrations"),
                        a("https://astro.build/showcase/").text("Site showcase"),
                        a("https://astro.build/agencies/").text("Agencies")));
    var menu =
        Button.icon("Show Menu", span().text("☰"))
            .command(drawer.dialogRef(), BuiltinCommand.SHOW_MODAL);
    return DocumentElement.of(
            header()
                .attr("class", "site-header")
                .child(
                    div()
                        .attr("class", "header-inner")
                        .children(
                            a("https://astro.build/")
                                .attr("class", "logo-link")
                                .attr("title", "Home")
                                .children(
                                    span().attr("class", "sr-only").text("Astro Logo"),
                                    ui.svgDecorative(
                                        "/assets/astro-logo.svg", "assets/astro-logo.svg")),
                            nav()
                                .attr("class", "desktop-nav")
                                .ariaLabel("Primary")
                                .children(
                                    a("https://docs.astro.build/")
                                        .attr("class", "nav-link")
                                        .text("Documentation"),
                                    a("https://astro.build/blog/")
                                        .attr("class", "nav-link")
                                        .text("Blog"),
                                    Dropdown.of("Resources")
                                        .scopeId("nav-resources")
                                        .item(
                                            Dropdown.Item.link(
                                                "https://astro.build/themes/", "Themes"))
                                        .item(
                                            Dropdown.Item.link(
                                                "https://astro.build/integrations/",
                                                "Integrations"))
                                        .item(
                                            Dropdown.Item.link(
                                                "https://astro.build/showcase/", "Site showcase"))
                                        .item(
                                            Dropdown.Item.link(
                                                "https://play.astro.build", "Playground"))
                                        .item(
                                            Dropdown.Item.link(
                                                "https://docs.astro.build/en/tutorial/0-introduction/",
                                                "Tutorials")),
                                    Dropdown.of("Community")
                                        .scopeId("nav-community")
                                        .item(
                                            Dropdown.Item.link(
                                                "https://astro.build/chat/", "Discord"))
                                        .item(
                                            Dropdown.Item.link(
                                                "https://opencollective.com/astrodotbuild",
                                                "Sponsors"))
                                        .item(
                                            Dropdown.Item.link(
                                                "https://shop.astro.build/", "Merch")),
                                    Dropdown.of("Enterprise")
                                        .scopeId("nav-enterprise")
                                        .item(
                                            Dropdown.Item.link(
                                                "https://astro.build/agencies/", "Agencies"))
                                        .item(
                                            Dropdown.Item.link(
                                                "https://astro.build/case-studies/",
                                                "Case studies"))),
                            div()
                                .attr("class", "header-social")
                                .child(
                                    a("https://github.com/withastro/astro")
                                        .ariaLabel("Go to Astro's GitHub repo")
                                        .child(
                                            ui.svgDecorative(
                                                "/assets/icons/github.svg",
                                                "assets/icons/github.svg"))),
                            span().attr("class", "menu-button").child(menu))))
        .child(Documents.deferred(drawer, 10));
  }

  DocumentContent siteFooter() {
    return footer()
        .attr("class", "site-footer")
        .child(
            div()
                .attr("class", "footer-inner")
                .children(
                    div()
                        .attr("class", "footer-grid")
                        .children(
                            newsletter(),
                            linkGroup(
                                "Resources",
                                new String[][] {
                                  {"Docs", "https://docs.astro.build/en/getting-started/"},
                                  {"Themes", "https://astro.build/themes/"},
                                  {"Integrations", "https://astro.build/integrations/"},
                                  {"Playground", "https://play.astro.build/"},
                                  {"Site showcase", "https://astro.build/showcase/"},
                                  {"Starter templates", "https://astro.new/"}
                                }),
                            linkGroup(
                                "About",
                                new String[][] {
                                  {"Blog", "https://astro.build/blog/"},
                                  {"Case studies", "https://astro.build/case-studies/"},
                                  {"Partner with us", "https://astro.build/partnerships/"},
                                  {"Press", "https://astro.build/press/"},
                                  {"Agencies", "https://astro.build/agencies/"}
                                }),
                            linkGroup(
                                "Community",
                                new String[][] {
                                  {
                                    "Contributing",
                                    "https://github.com/withastro/astro/blob/main/CONTRIBUTING.md"
                                  },
                                  {"Sponsors", "https://opencollective.com/astrodotbuild"},
                                  {"Wallpapers", "https://astro.build/wallpapers/"},
                                  {"Swag Shop", "https://shop.astro.build"}
                                }),
                            linkGroup(
                                "Legal",
                                new String[][] {
                                  {"Telemetry", "https://astro.build/telemetry/"},
                                  {"Privacy Policy", "https://astro.build/privacy/"},
                                  {"Terms of Service", "https://astro.build/terms/"}
                                })),
                    div()
                        .attr("class", "legal")
                        .children(
                            div()
                                .children(
                                    a("https://github.com/withastro/astro/blob/main/LICENSE")
                                        .text("MIT License © 2026 "),
                                    a("https://github.com/withastro/astro/graphs/contributors")
                                        .text("Astro Contributors")),
                            socialRow())));
  }

  private TagElement newsletter() {
    return div()
        .attr("class", "newsletter")
        .children(
            p().text("Let's keep in touch"),
            p().text("Enter your email to stay up to date with the latest updates from Astro."),
            form()
                .attr("action", "https://buttondown.email/api/emails/embed-subscribe/withastro")
                .attr("method", "post")
                .children(
                    Elements.label().attr("for", "bd-email").attr("class", "sr-only").text("Email"),
                    Elements.input(InputType.EMAIL)
                        .id(dev.nthings.tessera.core.ElementRef.page("bd-email"))
                        .attr("name", "email")
                        .attr("placeholder", "your@email.com")
                        .boolAttr("required"),
                    button().attr("type", "submit").text("Subscribe to our newsletter")));
  }

  private TagElement linkGroup(String title, String[][] links) {
    var list = ul();
    for (var link : links) {
      list.child(li().child(a(link[1]).text(link[0])));
    }
    return Elements.section().children(h2().text(title), list);
  }

  private TagElement socialRow() {
    var row = div().attr("class", "social-row");
    String[][] social = {
      {"bluesky", "https://bsky.app/profile/astro.build", "Follow Astro on Bluesky"},
      {"discord", "https://astro.build/chat/", "Join the Astro community on Discord"},
      {"github", "https://github.com/withastro/astro", "Go to Astro's GitHub repo"},
      {"linkedin", "https://www.linkedin.com/company/withastro", "Follow Astro on LinkedIn"},
      {"mastodon", "https://m.webtoo.ls/@astro", "Follow Astro on Mastodon"},
      {
        "reddit",
        "https://www.reddit.com/r/withastro/",
        "Join the official Astro community on Reddit"
      },
      {"twitter", "https://x.com/astrodotbuild", "Follow Astro on x.com (formerly Twitter)"},
      {"youtube", "https://www.youtube.com/@astrodotbuild", "Follow Astro on YouTube"}
    };
    for (var item : social) {
      row.child(
          a(item[1])
              .ariaLabel(item[2])
              .child(
                  ui.svg(
                      "/assets/icons/" + item[0] + ".svg",
                      "assets/icons/" + item[0] + ".svg",
                      item[2])));
    }
    return row;
  }
}
