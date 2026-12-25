package dev.nthings.tessera.starlight;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.core.Elements.label;
import static dev.nthings.tessera.core.Elements.li;
import static dev.nthings.tessera.core.Elements.nav;
import static dev.nthings.tessera.core.Elements.option;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.core.Elements.span;
import static dev.nthings.tessera.core.Elements.ul;

import dev.nthings.tessera.components.ColorSchemeToggle;
import dev.nthings.tessera.components.DocPager;
import dev.nthings.tessera.components.Drawer;
import dev.nthings.tessera.components.Image;
import dev.nthings.tessera.components.Link;
import dev.nthings.tessera.components.SearchPalette;
import dev.nthings.tessera.core.AriaCurrent;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.document.DocumentComponent;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.document.components.SocialMeta;
import dev.nthings.tessera.document.components.TableOfContents;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// Shared Starlight chrome: header, search, theme and language controls, sidebar, and outline.
record StarlightChrome(
    boolean splash,
    boolean docs,
    String title,
    String description,
    DocumentContent body,
    @Nullable String previousHref,
    @Nullable String previousLabel,
    @Nullable String nextHref,
    @Nullable String nextLabel)
    implements DocumentComponent {

  @Override
  public DocumentContent expand(DocumentContext context) {
    context.contributeScript(
        PageScript.fromResource("starlight-chrome", StarlightChrome.class, "/starlight-chrome.js"));

    var search =
        SearchPalette.of()
            .scopeId("starlight-search")
            .placeholder("Search")
            .triggerLabel("Search")
            .index("/search-index.json");
    for (var item : StarlightNav.localPages()) {
      search.item("Docs", item.href(), item.label());
    }
    search.item("Docs", "/", "Starlight");

    var menu = Drawer.of("Menu").scopeId("starlight-menu").side(Drawer.Side.INLINE_START);
    menu.body(sidebar(context, true));

    var page =
        DocumentElement.of(div().attr("class", splash ? "page splash" : "page docs"))
            .child(header(search, menu, docs))
            .child(frame(context, search));
    if (docs) {
      page = page.child(Documents.deferred(menu, 20));
    }
    return page
        .child(Documents.deferred(search, 30))
        .child(SocialMeta.of(title).description(description).image(StarlightAssets.OG).siteName("Starlight"));
  }

  private DocumentContent frame(DocumentContext context, SearchPalette search) {
    if (splash) {
      return DocumentElement.of(
              Elements.main().attr("class", "splash-main").id(ElementRef.page("starlight-main")))
          .child(body);
    }
    var article =
        DocumentElement.of(
                Elements.article()
                    .attr("class", "doc-article")
                    .child(h1(title).attr("class", "doc-title").fontWeight(600)))
            .child(body);
    if (docs) {
      article = article.child(meta()).child(pager());
    }
    var main =
        DocumentElement.of(
                Elements.main().attr("class", "docs-main").id(ElementRef.page("starlight-main")))
            .child(article);
    if (docs) {
      main =
          main.child(
              DocumentElement.of(Elements.aside().attr("class", "toc-rail"))
                  .child(TableOfContents.of("On this page").levels(2, 3)));
    }
    var layout = DocumentElement.of(div().attr("class", "docs-frame"));
    if (docs) {
      layout = layout.child(sidebar(context, false));
    }
    return layout.child(main);
  }

  private TagElement header(SearchPalette search, Drawer menu, boolean showMenu) {
    var brand =
        a("/")
            .attr("class", "site-title")
            .child(
                Image.of(StarlightAssets.LOGO_DARK, "")
                    .dimensions(161, 40)
                    .element(
                        img ->
                            img.role(Role.PRESENTATION)
                                .attr("class", "logo-dark")
                                .inlineSize(CssLength.rem(10.0625))))
            .child(
                Image.of(StarlightAssets.LOGO_LIGHT, "")
                    .dimensions(161, 40)
                    .element(
                        img ->
                            img.role(Role.PRESENTATION)
                                .attr("class", "logo-light")
                                .inlineSize(CssLength.rem(10.0625))))
            .child(span("Starlight").visuallyHidden());

    var searchTrigger =
        search
            .triggerButton()
            .attr("class", "search-trigger")
            .inlineSize(CssLength.min(CssLength.rem(22), CssLength.pct(100)));

    var theme =
        label()
            .attr("class", "theme-select")
            .child(span().visuallyHidden().text("Select theme"))
            .child(StarlightIcons.moon())
            .child(
                Elements.select()
                    .attr("data-starlight-theme", "")
                    .ariaLabel("Select theme")
                    .child(option("dark", "Dark"))
                    .child(option("light", "Light"))
                    .child(option("auto", "Auto").boolAttr("selected")));

    var language =
        label()
            .attr("class", "lang-select")
            .child(span().visuallyHidden().text("Select language"))
            .child(StarlightIcons.language())
            .child(
                Elements.select()
                    .ariaLabel("Select language")
                    .child(option("en", "English").boolAttr("selected")));

    var right =
        div()
            .attr("class", "header-right")
            .child(
                a("https://github.com/withastro/starlight")
                    .attr("class", "social")
                    .ariaLabel("GitHub")
                    .child(StarlightIcons.github()))
            .child(
                a("https://astro.build/chat")
                    .attr("class", "social")
                    .ariaLabel("Discord")
                    .child(StarlightIcons.discord()))
            .child(theme)
            .child(language)
            .child(span().visuallyHidden().child(ColorSchemeToggle.of()));

    var bar =
        div().attr("class", "header-bar").child(brand).child(searchTrigger).child(right);
    if (showMenu) {
      bar.child(
          span()
              .attr("class", "menu-button")
              .child(menu.triggerButton("Menu").toTagElement()));
    }
    return Elements.header().attr("class", "site-header").child(bar);
  }

  private TagElement sidebar(DocumentContext context, boolean drawer) {
    var here = context.address();
    var list = ul().attr("class", "sidebar-groups");
    for (var group : StarlightNav.GROUPS) {
      var items = ul();
      for (var item : group.items()) {
        var link = a(item.href()).child(span(item.label()));
        if (here.isPresent() && here.get().isCurrent(item.href())) {
          link.ariaCurrent(AriaCurrent.PAGE).attr("class", "current");
        }
        items.child(li(link));
      }
      list.child(
          li(
              Elements.details()
                  .boolAttr("open")
                  .child(Elements.summary(group.label()))
                  .child(items)));
    }
    var nav = nav().ariaLabel("Main").attr("class", drawer ? "sidebar drawer-sidebar" : "sidebar").child(list);
    return nav;
  }

  private TagElement meta() {
    return div()
        .attr("class", "page-meta")
        .child(
            a("https://github.com/withastro/starlight/edit/main/docs/src/content/docs/getting-started.mdx")
                .text("Edit page"))
        .child(
            p()
                .child(span("Last updated: "))
                .child(Elements.el(dev.nthings.tessera.core.HtmlTag.TIME).attr("datetime", "2025-10-15").text("Oct 15, 2025")));
  }

  private DocPager pager() {
    var pager = DocPager.of().label("Documentation pagination");
    if (previousHref != null && previousLabel != null) {
      pager.previous(new Link(previousHref, previousLabel));
    }
    if (nextHref != null && nextLabel != null) {
      pager.next(new Link(nextHref, nextLabel));
    }
    return pager;
  }
}
