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
import dev.nthings.tessera.components.Icon;
import dev.nthings.tessera.components.Link;
import dev.nthings.tessera.core.BuiltinCommand;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.Documents;
import java.util.List;

/// Header, mobile drawer, and footer chrome shared by the homepage.
final class Chrome {
  private final Ui ui;

  Chrome(Ui ui) {
    this.ui = ui;
  }

  DocumentContent skipLink() {
    return a("#main", "Skip to content")
        .fixed().insetInlineStart(CssLength.rem(1)).insetBlockStart(CssLength.rem(-8))
        .zIndex(50).px(CssLength.rem(1)).py(CssLength.rem(.5))
        .bg(CssColor.white()).textColor(CssColor.srgb(0x060913))
        .on(State.FOCUS_VISIBLE, s -> s.insetBlockStart(CssLength.rem(1)).focusRing(CssColor.white()));
  }

  private record Group(String id, String label, List<Link> links) {
    Dropdown dropdown() {
      var dropdown = Dropdown.of(label).scopeId(id).unstyled()
          .triggerContent(name -> Elements.fragment(span(name),
              Icon.stroked(14, Icon.path("M5 9l7 7 7-7"))))
          .scopeStyles(Palette::menu);
      for (var link : links) {
        dropdown.item(Dropdown.Item.link(link.href(), link.label()));
      }
      return dropdown;
    }
  }

  DocumentContent siteHeader() {
    var resources = new Group("nav-resources", "Resources", List.of(
        new Link("https://astro.build/themes/", "Themes"),
        new Link("https://astro.build/integrations/", "Integrations"),
        new Link("https://astro.build/showcase/", "Site showcase"),
        new Link("https://play.astro.build", "Playground"),
        new Link("https://docs.astro.build/en/tutorial/0-introduction/", "Tutorials")));
    var community = new Group("nav-community", "Community", List.of(
        new Link("https://astro.build/chat/", "Discord"),
        new Link("https://opencollective.com/astrodotbuild", "Sponsors"),
        new Link("https://shop.astro.build/", "Merch")));
    var enterprise = new Group("nav-enterprise", "Enterprise", List.of(
        new Link("https://astro.build/agencies/", "Agencies"),
        new Link("https://astro.build/case-studies/", "Case studies")));
    var mobile = nav().ariaLabel("Primary").children(
        a("https://docs.astro.build/", "Documentation"),
        a("https://astro.build/blog/", "Blog"));
    for (var group : List.of(resources, community, enterprise)) {
      for (var link : group.links()) {
        mobile.child(a(link.href(), link.label()));
      }
    }
    mobile.child(a("https://github.com/withastro/astro", "GitHub"));
    var drawer = Drawer.of("Menu").scopeId("site-menu").body(mobile);
    var menu =
        Button.icon("Show Menu",
                ui.svgDecorative("/assets/icons/menu-hamburger.svg", "assets/icons/menu-hamburger.svg"))
            .command(drawer.dialogRef(), BuiltinCommand.SHOW_MODAL)
            .toTagElement().fontSize(CssLength.px(20)).justifyEnd();
    return DocumentElement.of(
            header()
                .attr("class", "site-header")
                .child(
                    div()
                        .attr("class", "header-inner")
                        .children(
                            a("/")
                                .attr("class", "logo-link")
                                .attr("title", "Home")
                                .children(
                                    span().attr("class", "sr-only").text("Astro home"),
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
                                    resources.dropdown(),
                                    community.dropdown(),
                                    enterprise.dropdown()),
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
