package dev.nthings.tessera.astrohomepage;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.article;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.core.Elements.h2;
import static dev.nthings.tessera.core.Elements.h3;
import static dev.nthings.tessera.core.Elements.main;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.core.Elements.section;
import static dev.nthings.tessera.core.Elements.span;
import static dev.nthings.tessera.core.Elements.strong;

import dev.nthings.tessera.components.CodeBlock;
import dev.nthings.tessera.components.ContentTabs;
import dev.nthings.tessera.components.Size;
import dev.nthings.tessera.components.Image;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.HtmlTag;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Animatable;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.Breakpoints;
import dev.nthings.tessera.css.Container;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssContent;
import dev.nthings.tessera.css.CssDuration;
import dev.nthings.tessera.css.CssImage;
import dev.nthings.tessera.css.CssImage.Stop;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Easing;
import dev.nthings.tessera.css.GridTemplate;
import dev.nthings.tessera.css.GridTrack;
import dev.nthings.tessera.css.Group;
import dev.nthings.tessera.css.Layout;
import dev.nthings.tessera.css.Overflow;
import dev.nthings.tessera.css.ResponsiveGrid;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.TrackList;
import dev.nthings.tessera.css.Transition;
import dev.nthings.tessera.document.DocumentComponent;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.document.components.HeroImage;
import org.jspecify.annotations.Nullable;

/// Marketing homepage body: hero through sponsors.
final class HomePage implements DocumentComponent {
  private static final Container PAGE = Container.named("astro", Container.Type.INLINE_SIZE);
  enum Width { PHONE, TABLET, DESKTOP }

  static final Breakpoints<Width> WIDTHS = Breakpoints.of(PAGE, Width.PHONE)
      .at(CssLength.rem(48), Width.TABLET)
      .at(CssLength.rem(64), Width.DESKTOP);

  private static final ResponsiveGrid EXAMPLE = ResponsiveGrid.of(WIDTHS, width -> switch (width) {
    case PHONE -> GridTemplate.of("preview", "source");
    case TABLET, DESKTOP -> GridTemplate.of("source preview")
        .columns(GridTrack.minmax(CssLength.zero(), GridTrack.fr(2)), GridTrack.flexible());
  });

  private final Ui ui;
  private final Chrome chrome;

  HomePage(Ui ui, Chrome chrome) {
    this.ui = ui;
    this.chrome = chrome;
  }

  @Override
  public DocumentContent expand(DocumentContext context) {
    context.contributeHead(
        Elements.el(HtmlTag.LINK).attr("rel", "stylesheet").attr("href", "/assets/astro-home.css"));
    context.contributeScript(PageScript.fromResource("astro-copy", HomePage.class, "/copy.js"));
    return Documents.fragment(
        chrome.skipLink(),
        chrome.siteHeader(),
        DocumentElement.of(main().id(ElementRef.page("main")).container(PAGE))
            .children(
                hero(),
                intro(),
                islands(),
                lockin(),
                features(),
                themes(),
                agencies(),
                finalCta(),
                sponsors()),
        chrome.siteFooter());
  }

  private DocumentContent hero() {
    return DocumentElement.of(section().attr("class", "hero").relative())
        .children(
            HeroImage.of(
                ui.decorative("/assets/hero-background.png", 2353, 1969)
                    .element(el -> el.attr("class", "hero-bg"))),
            div()
                .attr("class", "hero-copy")
                .styles(Layout.center(CssLength.rem(46)))
                .styles(Layout.stack(CssLength.rem(1.25)))
                .itemsCenter()
                .on(WIDTHS.atLeast(Width.TABLET), s -> s.gap(CssLength.rem(1.5)))
                .on(WIDTHS.only(Width.DESKTOP), s -> s.gap(CssLength.rem(2)))
                .children(
                    a("https://astro.build/blog/astro-750/")
                        .attr("class", "announce")
                        .children(
                            span().attr("class", "announce-title").text("Astro 7.5"),
                            span()
                                .attr("class", "announce-sub")
                                .children(span().text("Available now!"), span().text("→"))),
                    div()
                        .children(
                            h1("The web framework for content-driven websites"),
                            p().attr("class", "hero-lead")
                                .text(
                                    "Astro powers the world's fastest marketing sites, blogs,"
                                        + " e-commerce websites, and more.")),
                    getStarted()),
            logoWall());
  }

  private TagElement getStarted() {
    return div()
        .styles(Layout.stack(CssLength.rem(0.5)))
        .styles(Layout.center(CssLength.rem(17.375)))
        .children(ui.primaryCta("https://docs.astro.build/", "Get Started"), ui.installChip());
  }

  private TagElement logoWall() {
    String[][] logos = {
      {"google", "Google"},
      {"unilever", "Unilever"},
      {"visa", "Visa"},
      {"microsoft", "Microsoft"},
      {"porsche", "Porsche"},
      {"open-ai", "OpenAI"},
      {"netlify", "Netlify"},
      {"nordvpn", "NordVPN"},
      {"cloudflare", "Cloudflare"},
      {"nbc-news", "NBC News"},
      {"theguardian", "The Guardian"},
      {"michelin", "Michelin"},
      {"proton", "Proton"},
      {"webflow", "Webflow"}
    };
    var row = div().attr("class", "logo-row");
    for (var logo : logos) {
      row.child(
          ui.svg("/assets/logos/" + logo[0] + ".svg", "assets/logos/" + logo[0] + ".svg", logo[1])
              .element(el -> el.attr("class", "logo-" + logo[0])));
    }
    return div()
        .attr("class", "logo-wall")
        .children(p("Used by the largest companies around the world:"), row);
  }

  private static TagElement cardGrid(CssLength gap) {
    return div().grid().gap(gap)
        .responsive(WIDTHS, (width, style) -> style.gridColumns(TrackList.equal(switch (width) {
          case PHONE -> 1;
          case TABLET -> 2;
          case DESKTOP -> 3;
        })));
  }

  private TagElement intro() {
    return section()
        .attr("class", "section intro")
        .children(
            span().attr("class", "kicker").text("What is Astro?"),
            h2().children(
                    strong("Astro"),
                    Elements.text(
                        " is a JavaScript web framework optimized for building fast, content-driven"
                            + " websites.")),
            cardGrid(CssLength.rem(2))
                .attr("class", "intro-grid")
                .mt(CssLength.rem(2))
                .on(WIDTHS.atLeast(Width.TABLET), s -> s.gap(CssLength.rem(3)).mt(CssLength.rem(3)))
                .children(
                    introPoint(
                        "gem-blue",
                        "/assets/icons/server-line.svg",
                        "assets/icons/server-line.svg",
                        "Server-First",
                        "Astro improves website performance by rendering components on the server,"
                            + " sending lightweight HTML to the browser with zero unnecessary"
                            + " JavaScript overhead."),
                    introPoint(
                        "gem-pink",
                        "/assets/icons/file-list-3-line.svg",
                        "assets/icons/file-list-3-line.svg",
                        "Content-Driven",
                        "Astro was designed to work with your content, no matter where it lives."
                            + " Load data from your file system, external API, or your favorite"
                            + " CMS."),
                    introPoint(
                        "gem-orange",
                        "/assets/icons/dashboard-line.svg",
                        "assets/icons/dashboard-line.svg",
                        "Customizable",
                        "Extend Astro with your favorite tools. Bring your own JavaScript UI"
                            + " components, CSS libraries, themes, integrations, and more.")));
  }

  private TagElement introPoint(
      String gem, String src, String relative, String title, String body) {
    return div()
        .children(
            div().attr("class", "gem " + gem).child(ui.svgDecorative(src, relative)),
            h2(title),
            p(body));
  }

  private TagElement islands() {
    return section()
        .attr("class", "section")
        .styles(Artwork.stardust())
        .children(
            sectionCopy(
                "Best-In-Class Performance",
                "Astro Islands",
                "Islands optimize your website like no other web framework can. Leverage Astro's"
                    + " unique page load performance to improve conversion rates, Core Web Vitals,"
                    + " and SEO."),
            div()
                .attr("class", "score-card")
                .children(
                    p("% of real-world sites with good Core Web Vitals"),
                    score("Astro", "astro", 71, true),
                    score("WordPress", "wordpress", 48, false),
                    score("Gatsby", "gatsby", 45, false),
                    score("Next.js", "next-js", 35, false),
                    score("Nuxt", "nuxt", 28, false),
                    p().attr("class", "score-note")
                        .children(
                            a("https://httparchive.org/reports/techreport/tech"
                                    + "?client=mobile&tech=Astro,WordPress,Gatsby,Next.js,Nuxt.js"
                                    + "&geo=ALL&rank=ALL&page=1")
                                .text("View the full dataset"),
                            Elements.text(" · Based on real-world performance data from "),
                            a("https://httparchive.org/").text("HTTP Archive"),
                            Elements.text(" and the "),
                            a("https://developer.chrome.com/docs/crux").text("Chrome UX Report"),
                            Elements.text("."))));
  }

  private TagElement score(String label, String icon, int value, boolean glow) {
    return div()
        .attr("class", "score-row")
        .children(
            p().attr("class", "score-label").text(label),
            div()
                .attr("class", "score-track")
                .children(
                    div()
                        .attr("class", glow ? "score-fill glow" : "score-fill")
                        .inlineSize(dev.nthings.tessera.css.CssLength.pct(value))
                        .child(
                            ui.svg(
                                "/assets/logos/" + icon + ".svg",
                                "assets/logos/" + icon + ".svg",
                                label + " logo")),
                    p().attr("class", glow ? "score-value glow" : "score-value")
                        .text(value + "%")));
  }

  private TagElement lockin() {
    var tabs =
        ContentTabs.of("Ecosystem Tabs")
            .scopeId("framework-tabs")
            .unstyled()
            .tabLabel(tab -> span(tab.label()).attr("class", "framework-label")
                .attr("data-framework", tab.key()))
            .scopeStyles(Palette.TABS.defaults())
            .tab("react", "React", lockinPanel("jsx"))
            .tab("vue", "Vue", lockinPanel("vue"))
            .tab("preact", "Preact", lockinPanel("jsx"))
            .tab("svelte", "Svelte", lockinPanel("svelte"))
            .tab("solid", "Solid", lockinPanel("jsx"));
    return section()
        .attr("class", "section")
        .children(
            sectionCopy(
                "Maximum Flexibility",
                "Zero Lock-in",
                "Astro supports every major UI framework. Bring your existing components and take"
                    + " advantage of Astro's optimized client build performance."),
            ui.secondaryCta(
                "https://docs.astro.build/en/guides/integrations-guide/#official-integrations",
                "Integrate your favorite framework"),
            div().attr("class", "tabs-wrap").child(tabs));
  }

  private TagElement lockinPanel(String ext) {
    var source =
        "---\n"
            + "import BuyButton from '../components/BuyButton."
            + ext
            + "';\n"
            + "import { getProductDetails } from \"ecommerce-package\";\n"
            + "import ProductPageLayout from '../layouts/ProductPageLayout.astro';\n\n"
            + "const product = await getProductDetails(Astro.params.slug);\n"
            + "---\n\n"
            + "<ProductPageLayout>\n"
            + "  <img src={product.imageUrl} alt={product.imageAlt} />\n"
            + "  <h2>{product.name}</h2>\n"
            + "  <BuyButton id={product.id} client:load />\n"
            + "</ProductPageLayout>";
    return div()
        .styles(EXAMPLE)
        .gap(CssLength.rem(1))
        .mt(CssLength.rem(2.5))
        .on(WIDTHS.only(Width.PHONE), s -> s.mt(CssLength.rem(0.5)))
        .children(
            div().styles(EXAMPLE.area("source"))
                .attr("class", "code-pane")
                .child(CodeBlock.of(source).language("html").highlightLines(2, 12).plain()),
            div()
                .styles(EXAMPLE.area("preview"))
                .attr("class", "browser-frame")
                .children(
                    div().attr("class", "browser-bar").children(span(), span(), span()),
                    div()
                        .attr("class", "cap-preview")
                        .child(
                            div()
                                .attr("class", "cap-card")
                                .child(
                                    div()
                                        .attr("class", "cap-card-inner")
                                        .children(
                                            ui.img(
                                                "/assets/astro-cap.png",
                                                "Official Astro Cap Swag",
                                                452,
                                                452),
                                            div()
                                                .attr("class", "cap-meta")
                                                .children(h2("Snapback Cap"), p("$25.00")),
                                            Elements.button()
                                                .attr("type", "button")
                                                .boolAttr("disabled")
                                                .text("Add to cart"))))));
  }

  private TagElement features() {
    return section()
        .attr("class", "section")
        .children(
            sectionCopy(
                "Everything you need",
                "Fully Featured",
                "Astro comes with everything you need to build a modern website. Need more? Extend"
                    + " Astro with integrations."),
            cardGrid(CssLength.rem(0.5))
                .mt(CssLength.rem(2))
                .on(WIDTHS.atLeast(Width.TABLET), s -> s.gap(CssLength.rem(1)))
                .children(
                    feature(
                        "tall",
                        "Content Collections",
                        "https://docs.astro.build/en/guides/content-collections/",
                        "Organize your Markdown and MDX with built-in TypeScript type-safety and"
                            + " frontmatter validation.",
                        Artwork.files()),
                    feature(
                        "tall",
                        "Zero JavaScript, By Default",
                        "https://docs.astro.build/en/basics/astro-components/",
                        "Astro only ships the JavaScript you need and automatically strips away the"
                            + " rest for a faster website.",
                        div().attr("class", "zero-num").text("0")),
                    feature(
                        "tall",
                        "View Transitions",
                        "https://docs.astro.build/en/guides/view-transitions/",
                        "Seamlessly morph, fade, and swipe across pages with built-in,"
                            + " browser-native View Transition APIs.",
                        div().attr("class", "transition-preview").ariaHidden(true)
                            .children(span(), span(), span(), span(), span())),
                    feature(
                        "wide",
                        "Optimized Images",
                        "https://docs.astro.build/en/guides/images/#astro-components-for-images",
                        "Eliminate layout shift and serve optimized, modern image formats with"
                            + " Astro’s built-in components and utilities.",
                        Artwork.images()),
                    feature(
                        "",
                        "UI Integrations",
                        "https://docs.astro.build/en/guides/framework-components/",
                        "Bring your favorite UI frameworks and component libraries with Astro's"
                            + " flexible island architecture.",
                        frameworkIcons()),
                    feature(
                        "tall",
                        "File-Based Routing",
                        "https://docs.astro.build/en/guides/routing/",
                        "Astro’s flexible routing system lets you understand your site’s structure"
                            + " at a glance.",
                        div()
                            .attr("class", "feature-body")
                            .child(
                                Elements.ul(
                                    Elements.li("pages"),
                                    Elements.li("api / json.ts"),
                                    Elements.li("blog / [slug].astro"),
                                    Elements.li("404.astro"),
                                    Elements.li("about.astro"),
                                    Elements.li("index.astro"))
                                    .styles(Layout.stack(CssLength.rem(0.375))))),
                    feature(
                        "",
                        "Middleware",
                        "https://docs.astro.build/en/guides/middleware/",
                        "Wrap incoming requests with custom logic like authentication, logging, or"
                            + " data fetching.",
                        div()),
                    feature(
                        "",
                        "Actions",
                        "https://docs.astro.build/en/guides/actions/",
                        "Write type-safe backend functions that you can call directly from your"
                            + " frontend JavaScript client code.",
                        div()),
                    feature(
                        "",
                        "Deployment Adapters",
                        "https://astro.build/integrations/?search=&categories%5B%5D=adapters",
                        "One-line configuration for Netlify, Vercel, AWS, or your favorite hosting"
                            + " platform.",
                        adapterIcons()),
                    feature(
                        "tall",
                        "Simple Templating",
                        "https://docs.astro.build/en/basics/astro-components/",
                        "If you know HTML, you already know enough to write your first Astro"
                            + " component. Build powerful server components everyone on your team"
                            + " understands.",
                        CodeBlock.ofLines(
                            "---",
                            "const { name } = Astro.props;",
                            "---",
                            "",
                            "<article>",
                            "  <h1>Hello, {name}!</h1>",
                            "</article>").language("html").plain()),
                    feature(
                        "",
                        "Instant Page Loads",
                        "https://docs.astro.build/en/guides/prefetch/",
                        "Optimize page loading with intelligent automatic prefetching. Pick from"
                            + " the built-in presets or tailor a strategy perfect for your site.",
                        div()),
                    feature(
                        "",
                        "AI-Ready",
                        "https://docs.astro.build/en/guides/build-with-ai/",
                        "Integrate Astro’s official MCP server and context files with your favorite"
                            + " AI tools for a best-in-class development experience.",
                        div()),
                    feature(
                        "",
                        "Environment Variables",
                        "https://docs.astro.build/en/guides/environment-variables/",
                        "Avoid common configuration mistakes with a built-in API to manage your"
                            + " environment variables.",
                        div()),
                    feature(
                        "",
                        "Dev Toolbar",
                        "https://docs.astro.build/en/guides/dev-toolbar/",
                        "Extend your development environment with apps and integrations for the"
                            + " built-in development toolbar.",
                        div())));
  }

  private TagElement feature(
      String layout, String title, String href, String description, IntoElement media) {
    return article()
        .attr("class", "feature-card").isolate()
        .styles(Layout.stack(CssLength.zero()))
        .onlyIf(layout.equals("tall"), card -> card.justifyBetween()
            .on(WIDTHS.atLeast(Width.TABLET), s -> s.rowSpan(2)))
        .onlyIf(layout.equals("wide"), card -> card.on(WIDTHS.atLeast(Width.TABLET),
            s -> s.colSpan(2).grid().gridColumns(TrackList.equal(2))))
        .children(
            div()
                .p(CssLength.rem(1))
                .on(WIDTHS.atLeast(Width.TABLET), body -> body.p(CssLength.rem(1.5)))
                .children(
                    h3().child(a(href).text(title)
                        .after(s -> s.content(CssContent.empty()).absolute().inset(CssLength.zero()).zIndex(1))),
                    p(description)
                        .fontSize(CssLength.rem(0.875))
                        .lineHeight(1.43)
                        .on(WIDTHS.only(Width.DESKTOP),
                            text -> text.fontSize(CssLength.rem(1)).lineHeight(1.5))),
            media);
  }

  private TagElement frameworkIcons() {
    var row = div().attr("class", "framework-row");
    String[][] icons = {
      {"react-logomark", "React"},
      {"vue-logomark", "Vue"},
      {"svelte-logomark", "Svelte"},
      {"angular", "Angular"},
      {"preact-logomark", "Preact"},
      {"solidjs-icon", "Solid"},
      {"qwik", "Qwik"}
    };
    for (var icon : icons) {
      row.child(
          ui.svg("/assets/logos/" + icon[0] + ".svg", "assets/logos/" + icon[0] + ".svg", icon[1]));
    }
    return row;
  }

  private TagElement adapterIcons() {
    var row = div().attr("class", "framework-row");
    String[][] icons = {
      {"node", "Node.js"},
      {"cloudflare-logomark", "Cloudflare"},
      {"vercel-logomark", "Vercel"},
      {"netlify-logomark", "Netlify"},
      {"sst", "SST"},
      {"deno", "Deno"},
      {"aws", "AWS"}
    };
    for (var icon : icons) {
      row.child(
          ui.svg("/assets/logos/" + icon[0] + ".svg", "assets/logos/" + icon[0] + ".svg", icon[1]));
    }
    return row;
  }

  private TagElement themes() {
    var tabs =
        ContentTabs.of("Theme categories")
            .scopeId("theme-tabs")
            .unstyled()
            .scopeStyles(Palette.TABS.resolve(Palette.Treatment.PILLS, Size.LG))
            .tab(
                "trending",
                "Trending",
                themeGrid(
                    new String[][] {
                      {
                        "starlight-lp.png",
                        "Starlight",
                        "Astro",
                        "/themes/details/starlight/",
                        "864",
                        "548"
                      },
                      {
                        "astroship.png",
                        "AstroShip",
                        "Web3Templates",
                        "/themes/details/astroship/",
                        "864",
                        "548"
                      },
                      {
                        "upstart.png",
                        "Upstart",
                        "GetAstroThemes",
                        "/themes/details/upstart-trendy-and-modern-theme-for-saas-startups/",
                        "864",
                        "548"
                      },
                      {
                        "prima-persona.png",
                        "Prima Persona",
                        "Lexington Themes",
                        "/themes/details/prima-persona/",
                        "864",
                        "548"
                      },
                      {
                        "darkrise.webp",
                        "Darkrise Astro",
                        "Themefisher",
                        "/themes/details/darkrise-astro/",
                        "864",
                        "548"
                      }
                    },
                    "more-themes.png",
                    "Browse more themes",
                    "https://astro.build/themes"))
            .tab(
                "ecommerce",
                "E-Commerce",
                themeGrid(
                    new String[][] {
                      {
                        "astro-shopify.png",
                        "Astro Shopify",
                        "thomasKn",
                        "/themes/details/astro-shopify/",
                        "864",
                        "1104"
                      },
                      {
                        "quick-store.png",
                        "Quick Store",
                        "Lexington Themes",
                        "/themes/details/quick-store/",
                        "864",
                        "1104"
                      },
                      {
                        "SKNCRE.png",
                        "SKNCRE",
                        "Bryan Robinson",
                        "/themes/details/skncre-a-hygraph-cosmetics-brand-e-commerce/",
                        "864",
                        "1104"
                      }
                    },
                    null,
                    null,
                    null))
            .tab(
                "blogs",
                "Blogs",
                themeGrid(
                    new String[][] {
                      {
                        "astro-nano.png",
                        "Astro Nano",
                        "Mark Horn",
                        "/themes/details/astronano/",
                        "864",
                        "548"
                      },
                      {
                        "stablo.png",
                        "Stablo",
                        "Web3Templates",
                        "/themes/details/stablo-blog-template/",
                        "864",
                        "548"
                      },
                      {
                        "microblog.png",
                        "Microblog",
                        "Lexington Themes",
                        "/themes/details/microblog/",
                        "864",
                        "548"
                      },
                      {
                        "dante.png",
                        "Dante",
                        "Asta Bankauske",
                        "/themes/details/dante/",
                        "864",
                        "548"
                      },
                      {
                        "brutal.png",
                        "Brutal",
                        "ElianCodes",
                        "/themes/details/brutal/",
                        "864",
                        "548"
                      },
                      {
                        "openblog.png",
                        "OpenBlog",
                        "danielcgilibert",
                        "/themes/details/openblog/",
                        "864",
                        "548"
                      }
                    },
                    null,
                    null,
                    null))
            .tab(
                "docs",
                "Docs",
                themeGrid(
                    new String[][] {
                      {
                        "starlight.png",
                        "Starlight",
                        "Astro",
                        "/themes/details/starlight/",
                        "864",
                        "1104"
                      },
                      {
                        "astro-design-system.png",
                        "Astro Design System",
                        "jordi",
                        "/themes/details/astro-design-system-docs/",
                        "864",
                        "1104"
                      },
                      {"ion.png", "Ion", "Louis Escher", "/themes/details/ion/", "864", "1104"}
                    },
                    null,
                    null,
                    null))
            .tab(
                "portfolios",
                "Portfolios",
                themeGrid(
                    new String[][] {
                      {
                        "astrofy.png",
                        "Astrofy",
                        "manuelernestog",
                        "/themes/details/astrofy-personal-porfolio-website-template/",
                        "864",
                        "548"
                      },
                      {
                        "swissfolio.png",
                        "Swissfolio",
                        "Lexington Themes",
                        "/themes/details/swissfolio/",
                        "864",
                        "548"
                      },
                      {
                        "gurido.png",
                        "Gurido",
                        "Lexington Themes",
                        "/themes/details/gurido/",
                        "864",
                        "548"
                      },
                      {
                        "share-your-links.png",
                        "ShareYourLinks",
                        "Angela Sofia Osorio",
                        "/themes/details/shareyourlinks/",
                        "864",
                        "548"
                      },
                      {
                        "esquelete-cv.png",
                        "Esquelete CV",
                        "Martín",
                        "/themes/details/esquelete-cv/",
                        "864",
                        "548"
                      }
                    },
                    "more-portfolio-themes.png",
                    "Browse more portfolio themes",
                    "https://astro.build/themes/1/?search=&categories%5B%5D=portfolio"))
            .tab(
                "landing",
                "Landing Pages",
                themeGrid(
                    new String[][] {
                      {
                        "sendit.png",
                        "Sendit",
                        "CloudCannon",
                        "/themes/details/sendit/",
                        "864",
                        "548"
                      },
                      {"stone.png", "Stone", "m6v3l9", "/themes/details/stone/", "864", "548"},
                      {
                        "positivus.png",
                        "Positivus",
                        "Manul Thanura",
                        "/themes/details/positivus/",
                        "864",
                        "548"
                      },
                      {"atom.png", "Atom", "Méschac Irung", "/themes/details/atom/", "864", "548"},
                      {
                        "astroplate.png",
                        "Astroplate",
                        "Zeon Studio",
                        "/themes/details/astroplate/",
                        "864",
                        "548"
                      }
                    },
                    "more-lp-themes.png",
                    "Browse more landing page themes",
                    "https://astro.build/themes/1/?search=&categories%5B%5D=landing-page"));
    return section()
        .attr("class", "section")
        .children(
            sectionCopy(
                "Ecosystem",
                "Themes",
                "Get started faster with a pre-built website theme for Astro. Customize it to make"
                    + " it your own."),
            div().attr("class", "tabs-wrap").child(tabs));
  }

  private static final Group THEME = Group.named("theme-preview");
  private static final CssImage SHADE = CssImage.linearGradient(180,
      new Stop(CssColor.srgb(0x060913, 0.5), CssLength.pct(0)),
      new Stop(CssColor.srgb(0x060913, 0.9), CssLength.pct(100)));
  private static final Transition FADE = Transition.of(
      CssDuration.ms(300), Easing.ease(), Animatable.OPACITY).whenMotionSafe();

  private static TagElement themeCard(String href, Image image, TagElement label) {
    return a(href)
        .attr("class", "theme-card")
        .group(THEME)
        .relative()
        .p(CssLength.rem(0.25))
        .overflow(Overflow.HIDDEN)
        .border(Border.hairline(CssColor.srgb(0x858b98, 0.2)))
        .rounded(CssLength.rem(0.75))
        .children(
            image.element(img -> img.block().rounded(CssLength.rem(0.5))
                .inlineSize(CssLength.pct(100)).blockSize(CssLength.auto())),
            div().absolute().inset(CssLength.zero()).flex().itemsCenter().justifyCenter()
                .backgroundImage(SHADE)
                .opacity(0)
                .transition(FADE)
                .on(THEME.anyOf(State.HOVER, State.FOCUS_WITHIN), s -> s.opacity(1))
                .child(label));
  }

  private TagElement themeGrid(
      String[][] themes,
      @Nullable String moreFile,
      @Nullable String moreTitle,
      @Nullable String moreHref) {
    var grid = cardGrid(CssLength.rem(0.5));
    for (int index = 0; index < themes.length; index++) {
      var theme = themes[index];
      // The compact gallery keeps four previews plus the link to the full catalog.
      boolean compactOmission = moreFile != null && themes.length == 5 && index == 3;
      var preview = ui.img(
          "/assets/themes/" + theme[0], theme[1] + " theme by " + theme[2],
          Integer.parseInt(theme[4]), Integer.parseInt(theme[5]));
      grid.child(
          themeCard("https://astro.build" + theme[3], preview,
              span().attr("class", "btn-secondary").text("View Theme"))
              .onlyIf(compactOmission, link -> link.on(WIDTHS.only(Width.PHONE), s -> s.hidden())));
    }
    if (moreFile != null && moreTitle != null && moreHref != null) {
      grid.child(themeCard(moreHref, ui.decorative("/assets/themes/" + moreFile, 1296, 822),
          span().text(moreTitle)));
    }
    return grid;
  }

  private TagElement agencies() {
    String[][] items = {
      {"bits-and-letters", "Bits and Letters", "1200", "630"},
      {"seibert", "Seibert", "1200", "630"},
      {"lucky-media", "Lucky Media", "2000", "1057"},
      {"makers-den", "Makers Den", "1200", "630"},
      {"bejamas", "Bejamas", "2000", "1050"},
      {"one-branding", "One Branding", "2000", "1050"},
      {"south-digital", "South Digital", "2000", "1050"}
    };
    var grid = div().attr("class", "agency-grid");
    for (var item : items) {
      grid.child(
          a("https://astro.build/agencies/" + item[0] + "/")
              .children(
                  span().attr("class", "sr-only").text(item[1]),
                  ui.decorative(
                      "/assets/agencies/" + item[0] + ".webp",
                      Integer.parseInt(item[2]),
                      Integer.parseInt(item[3]))));
    }
    return section()
        .attr("class", "section")
        .children(
            sectionCopy(
                "Astro Partner Agencies",
                "Get professional Astro support",
                "Find the right team for your project with an Astro Partner Agency. From landing"
                    + " pages to e-commerce, get the expert assistance you need."),
            ui.secondaryCta("https://astro.build/agencies/", "Explore partner agencies"),
            grid);
  }

  private TagElement finalCta() {
    return section()
        .attr("class", "section")
        .child(
            div()
                .attr("class", "final-cta")
                .children(
                    ui.decorative("/assets/final-cta.webp", 1280, 634)
                        .element(el -> el.attr("class", "bg")),
                    div()
                        .attr("class", "final-cta-inner")
                        .children(
                            h2("Start building with Astro today"),
                            getStarted())));
  }

  private TagElement sponsors() {
    return section()
        .attr("class", "section sponsors")
        .children(
            h2("Astro is free, open-source software made possible by these wonderful sponsors"),
            div()
                .attr("class", "sponsor-box")
                .children(
                    sponsorRow(
                        new String[][] {
                          {
                            "netlify",
                            "Netlify",
                            "https://www.netlify.com/?utm_campaign=Astro-2024&utm_source=astro-referral"
                          },
                          {
                            "cloudflare",
                            "Cloudflare",
                            "https://www.cloudflare.com/?utm_source=astro&utm_medium=astro&utm_campaign=astro"
                          }
                        }),
                    sponsorRow(
                        new String[][] {
                          {
                            "mux",
                            "Mux",
                            "https://www.mux.com?utm_campaign=21819274-Astro&utm_source=astro"
                          },
                          {
                            "imagekit",
                            "ImageKit",
                            "https://imagekit.io/?utm_source=astro&utm_medium=astro&utm_campaign=astro"
                          },
                          {
                            "cloudcannon",
                            "CloudCannon",
                            "https://cloudcannon.com?utm_campaign=57470090-astropartner&utm_source=astro"
                          }
                        }),
                    sponsorRow(
                        new String[][] {
                          {"mintlify", "Mintlify", "https://www.mintlify.com/"},
                          {
                            "cloudways",
                            "Cloudways",
                            "https://www.cloudways.com/en/velocity.php?id=1258368&data1=astro"
                          }
                        }),
                    smallSponsors()));
  }

  private TagElement sponsorRow(String[][] items) {
    var row = div().attr("class", "sponsor-row cols-" + items.length);
    for (var item : items) {
      row.child(
          a(item[2])
              .attr("rel", "sponsored")
              .children(
                  ui.svg(
                      "/assets/sponsors/" + item[0] + ".svg",
                      "assets/sponsors/" + item[0] + ".svg",
                      item[1])));
    }
    return row;
  }

  private TagElement smallSponsors() {
    var row = div().attr("class", "sponsor-small");
    String[][] items = {
      {"arcjet", "ArcJet", "https://arcjet.com/?ref=astro.build"},
      {"datadog", "Datadog", "https://www.datadoghq.com/"},
      {
        "databento",
        "Databento",
        "https://databento.com/?utm_source=astro&utm_medium=sponsor&utm_content=display"
      },
      {"n-ix", "N-iX", "https://www.n-ix.com/"},
      {"digineat", "DigiNeat", "https://www.digineat.com/"},
      {"choate-catalysts", "Choate Catalysts", "https://choatecatalysts.com/"}
    };
    for (var item : items) {
      row.child(
          a(item[2])
              .attr("rel", "sponsored")
              .children(
                  ui.svg(
                      "/assets/sponsors/" + item[0] + ".svg",
                      "assets/sponsors/" + item[0] + ".svg",
                      item[1])));
    }
    row.child(
        a("https://opencollective.com/astrodotbuild")
            .attr("rel", "sponsored")
            .children(
                ui.svg("/assets/icons/heart.svg", "assets/icons/heart.svg", "Sponsor Astro"),
                span().text("Sponsor Astro")));
    return row;
  }

  private TagElement sectionCopy(String kicker, String title, String description) {
    return div()
        .children(
            span().attr("class", "kicker").text(kicker),
            h2().child(strong(title)),
            p().attr("class", "section-lead").text(description));
  }
}
