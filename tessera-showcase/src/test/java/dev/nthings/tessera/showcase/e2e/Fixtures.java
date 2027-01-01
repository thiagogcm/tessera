package dev.nthings.tessera.showcase.e2e;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.blockquote;
import static dev.nthings.tessera.core.Elements.button;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.el;
import static dev.nthings.tessera.core.Elements.fragment;
import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.core.Elements.h2;
import static dev.nthings.tessera.core.Elements.li;
import static dev.nthings.tessera.core.Elements.main;
import static dev.nthings.tessera.core.Elements.ol;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.core.Elements.section;
import static dev.nthings.tessera.core.Elements.span;
import static dev.nthings.tessera.core.Elements.ul;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.components.Button;
import dev.nthings.tessera.components.Card;
import dev.nthings.tessera.components.Carousel;
import dev.nthings.tessera.components.CodeBlock;
import dev.nthings.tessera.components.ColorSchemeSelect;
import dev.nthings.tessera.components.ColorSchemeToggle;
import dev.nthings.tessera.components.ColorSchemeToggle.Choice;
import dev.nthings.tessera.components.ContentTabs;
import dev.nthings.tessera.components.DataTable;
import dev.nthings.tessera.components.Drawer;
import dev.nthings.tessera.components.Dropdown;
import dev.nthings.tessera.components.Field;
import dev.nthings.tessera.components.Forms;
import dev.nthings.tessera.components.Heading;
import dev.nthings.tessera.components.Icon;
import dev.nthings.tessera.components.Modal;
import dev.nthings.tessera.components.Prose;
import dev.nthings.tessera.components.SearchPalette;
import dev.nthings.tessera.components.Section;
import dev.nthings.tessera.components.StepList;
import dev.nthings.tessera.components.TableGrid;
import dev.nthings.tessera.components.TableGrid.Merge;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.FragmentElement;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.core.MathTag;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Animatable;
import dev.nthings.tessera.css.Animation;
import dev.nthings.tessera.css.BlendMode;
import dev.nthings.tessera.css.CssDuration;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.CssNumber;
import dev.nthings.tessera.css.Easing;
import dev.nthings.tessera.css.Keyframes;
import dev.nthings.tessera.css.OpenType;
import dev.nthings.tessera.css.OpticalSizing;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.Theme;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.Transition;
import dev.nthings.tessera.css.ViewTransition;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.document.components.DocLayout;
import dev.nthings.tessera.document.components.TableOfContents;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.CompiledSite;
import dev.nthings.tessera.site.SearchMetadata;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/// Small sites for situations the showcase pages do not cover: two search palettes on one page,
/// right-to-left content, fragment ids with unusual characters, inherited font settings,
/// transitions and view snapshots with unusual timing, and two densities of one theme. Each is
/// published at `/fixtures/<name>/`, with its stylesheet and scripts under `/assets/`.
final class Fixtures {

  /// Names of the fragment targets on the `ids` fixture, as authored.
  static final List<String> UNUSUAL_IDS = List.of("C#", "100%", "café", "release.notes");

  static final List<String> WIDGET_MODES = List.of("default", "refined", "plain");

  private Fixtures() {}

  /// Every compiled fixture site by name.
  static Map<String, CompiledSite> all() {
    var sites = new LinkedHashMap<String, CompiledSite>();
    for (var mode : WIDGET_MODES) {
      sites.put("widgets-" + mode, site("Widget controls", widgets(mode)));
    }
    sites.put(
        "worker", Compiler.forSite().compile(SiteDefinition.of(SiteRoute.of("/", WorkerIT.sum()))));
    sites.put("indexed", indexedSearch());
    sites.put("search", site("Search examples", searchPage()));
    sites.put(
        "scheme",
        site(
            "Theme controls",
            main()
                .children(
                    h1("Theme controls"),
                    ColorSchemeSelect.of("Theme")
                        .labels("Auto", "Light", "Dark")
                        .scopeStyles(scope ->
                            scope.part(
                                ColorSchemeSelect.CONTROL, s -> s.fontSize(CssLength.px(18)))),
                    ColorSchemeToggle.of()
                        .unstyled()
                        .choiceContent(choice -> span(choice.name())))));
    sites.put(
        "night",
        site(
            "Night mode",
            main()
                .children(
                    h1("Night mode"),
                    ColorSchemeToggle.of()
                        .choices(Choice.DARK, Choice.LIGHT)
                        .actionLabel(
                            choice -> choice == Choice.DARK ? "Switch to dark" : "Switch to light"),
                    ColorSchemeSelect.of("Appearance").choices(Choice.DARK, Choice.LIGHT))));
    sites.put("dialogs", site("Dialog layouts", dialogsPage()));
    sites.put("carousel", site("Carousel controls", carouselPage()));
    sites.put("compact", site("Compact controls", compactPage()));
    sites.put("rtl", site("Right to left", rtlPage()));
    sites.put("controls", site("External controls", controlsPage()));
    sites.put("ids", site("Fragment links", idsPage()));
    sites.put("text", site("Long-form text", textPage()));
    sites.put("article", site("Headings in long text", articlePage()));
    sites.put("tables", site("Wide and long tables", tablesPage()));
    sites.put("handbook", site("A long handbook", handbookPage()));
    sites.put("font-settings", site("Font settings", fontSettingsPage()));
    sites.put("motion", motion());
    sites.put("density-regular", site(Theme.defaults(), "Regular density", densityPage()));
    sites.put(
        "density-compact",
        site(
            Theme.defaults().with(Tokens.DENSITY, CssNumber.of(0.5)),
            "Compact density",
            densityPage()));
    return sites;
  }

  private static CompiledSite site(String title, TagElement body) {
    return site(Theme.defaults(), title, body);
  }

  private static CompiledSite site(Theme theme, String title, TagElement body) {
    return Compiler.forSite()
        .withTheme(theme)
        .compile(SiteDefinition.of(SiteRoute.of("/", PageDocument.of(title, body))));
  }

  /// Dialogs whose root lays out its content, which must not show them while closed, and a menu
  /// with a caller's own button for one of them.
  private static TagElement dialogsPage() {
    var modal = Modal.of("Deploy").unstyled().scopeStyles(s -> s.root(root -> root.grid()));
    var drawer = Drawer.of("Filters").scopeStyles(s -> s.root(root -> root.flex()));
    return main()
        .children(
            h1("Dialog layouts"),
            modal.triggerButton("Open modal"),
            modal,
            drawer.triggerButton("Open drawer"),
            drawer,
            Dropdown.of("Actions").item(modal.triggerButton("Review")));
  }

  /// A carousel with its own previous and next buttons outside the track.
  private static TagElement carouselPage() {
    var carousel = Carousel.of("Results");
    for (var i = 1; i <= 5; i++) {
      carousel.slide(p("Result " + i));
    }
    return main()
        .children(
            h1("Carousel controls"), carousel.previousButton(), carousel.nextButton(), carousel);
  }

  private static TagElement compactPage() {
    var search = SearchPalette.of().triggerLabel("Quick search").item("Guide", "#setup", "Setup");
    var command =
        CodeBlock.of("tool init")
            .plain()
            .scopeStyles(scope -> scope.part(CodeBlock.LINE, s -> s.px(CssLength.px(9))));
    var inner = ContentTabs.of("Inner").tab("read", "Read", p("Details"));
    var tabs =
        ContentTabs.of("Outer")
            .scopeStyles(scope ->
                scope
                    .part(ContentTabs.TAB, s -> s.fontSize(CssLength.px(17)))
                    .part(ContentTabs.SELECTED_TAB, s -> s.fontWeight(800))
                    .part(ContentTabs.ICON, icon -> icon.opacity(0.5))
                    .part(ContentTabs.ICON.whenParent(State.SELECTED), icon -> icon.opacity(1))
                    .part(ContentTabs.PANEL, s -> s.p(CssLength.px(3)))
                    .select(":scope .code-line", s -> s.px(CssLength.px(44))))
            .tab("init", "Init", command)
            .tab("more", "More", Icon.stroked(16, Icon.circle(12, 12, 8)), inner);
    return main()
        .children(h1("Compact controls"), search.triggerIcon())
        .child(
            TableOfContents.of("Contents")
                .initiallyCollapsed()
                .scopeStyles(s ->
                    s.part(TableOfContents.SUMMARY, label -> label.fontSize(CssLength.px(17)))
                        .part(TableOfContents.LINK, link -> link.fontSize(CssLength.px(15)))
                        .part(TableOfContents.CURRENT, link -> link.fontWeight(800))
                        .part(TableOfContents.CHEVRON, icon -> icon.opacity(0.5))
                        .part(TableOfContents.OPEN_CHEVRON, icon -> icon.opacity(1))))
        .child(Section.of("setup", "Setup").child(tabs))
        .child(Documents.deferred(search, 10));
  }

  /// Two tables wider than the page, one of them with sticky headers and more rows than fit the
  /// window, a long code line, and a table with grouped headers that becomes cards.
  private static TagElement tablesPage() {
    return main()
        .child(
            DocLayout.of(
                h1("Wide and long tables"),
                DataTable.of("Twenty columns", grid(20, 3)),
                CodeBlock.of("var line = \"" + "long ".repeat(60) + "end\";"),
                DataTable.of("Sixty rows", grid(20, 60))
                    .stickyHead(CssLength.px(40))
                    .stickyFirstColumn(),
                DataTable.of("Sales by quarter", groupedSales()).stackBelow(CssLength.rem(36))));
  }

  private static TableGrid groupedSales() {
    return TableGrid.of(
        TableGrid.head(
            TableGrid.row(
                TableGrid.cornerHeader("Region"), TableGrid.columnHeader("2026"), Merge.LEFT),
            TableGrid.row(Merge.UP, TableGrid.columnHeader("Q1"), TableGrid.columnHeader("Q2"))),
        TableGrid.body(
            TableGrid.row(TableGrid.sectionHeader("Americas"), Merge.LEFT, Merge.LEFT),
            TableGrid.row(TableGrid.rowHeader("East"), TableGrid.data("12"), TableGrid.data("15"))),
        TableGrid.foot(
            TableGrid.row(
                TableGrid.rowHeader("Total"), TableGrid.data("12"), TableGrid.data("15"))));
  }

  /// A grid whose cells read `row.column`, with one row header per row.
  private static TableGrid grid(int columns, int rows) {
    return TableGrid.of(
        TableGrid.head(
            new TableGrid.Row(
                IntStream.range(0, columns)
                    .<TableGrid.Entry>mapToObj(c -> TableGrid.columnHeader("Measurement " + c))
                    .toList(),
                null)),
        new TableGrid.Section(
            TableGrid.SectionKind.BODY,
            IntStream.range(0, rows)
                .mapToObj(r ->
                    new TableGrid.Row(
                        IntStream.range(0, columns)
                            .<TableGrid.Entry>mapToObj(c ->
                                c == 0
                                    ? TableGrid.rowHeader("Row " + r)
                                    : TableGrid.data(r + "." + c)
                                        .withAlign(TableGrid.Align.NUMERIC))
                            .toList(),
                        null))
                .toList()));
  }

  /// The elements a Markdown body has, directly in each of the two containers for long text.
  private static TagElement textPage() {
    return main()
        .child(DocLayout.of(longText()).scopeId("layout"))
        .child(Prose.of(longText()).scopeId("prose"));
  }

  private static TagElement longText() {
    return section(
        h1("Long-form text"),
        p("Paragraph"),
        ul(li("Item"), li(span("Parent"), ol(li("Nested")))),
        blockquote(p("Quote"), ul(li("Quoted"))),
        StepList.of("Step"));
  }

  /// Every heading level between paragraphs, one of them with a word wider than a phone, then a
  /// formula wider than a phone, in each of the two containers for long text.
  private static TagElement articlePage() {
    return main()
        .child(DocLayout.of(article()).scopeId("layout"))
        .child(Prose.of(article()).scopeId("prose"));
  }

  /// Sixty sections, more than an outline can list in one window.
  private static TagElement handbookPage() {
    return main()
        .child(
            DocLayout.of(h1("A long handbook"))
                .children(
                    IntStream.rangeClosed(1, 60)
                        .mapToObj(i ->
                            Section.of("rule-" + i, "Rule " + i)
                                .child(p("What rule " + i + " asks for. ".repeat(40))))));
  }

  private static FragmentElement article() {
    var article = fragment();
    for (var level = 1; level <= 6; level++) {
      article.children(
          Heading.of(level, "Level " + level),
          p("First paragraph at level " + level),
          p("Second paragraph with " + "a".repeat(64) + " at level " + level));
    }
    // One row, because Firefox breaks lines between the children of the root.
    var sum = el(MathTag.MROW);
    for (var i = 1; i <= 20; i++) {
      sum.children(
          el(MathTag.MFRAC).children(el(MathTag.MN).text("1"), el(MathTag.MN).text("" + i)),
          el(MathTag.MO).text("+"));
    }
    sum.child(el(MathTag.MI).text("x"));
    return article.child(div(el(MathTag.MATH).attr("display", "block").child(sum)));
  }

  private static TagElement fontSettingsPage() {
    return main()
        .fontStretch(90)
        .opticalSizing(OpticalSizing.NONE)
        .fontAxes(new OpenType.Axis("GRAD", 50))
        .fontFeatures(new OpenType.Feature("ss01", 1))
        .children(
            h1("Font settings"),
            Button.of("Save"),
            Field.of("Name", Forms.input("name", InputType.TEXT)));
  }

  /// A button that fades back only after a wait, and view transitions of the whole page. Without a
  /// type, the old snapshot fades out early in the transition. The `late` type delays the new one.
  private static CompiledSite motion() {
    var fade = Transition.of(CssDuration.ms(5000), Easing.linear(), Animatable.OPACITY);
    var button =
        button()
            .opacity(0.5)
            .transition(fade.delay(CssDuration.ms(5000)))
            .on(State.HOVER, s -> s.opacity(1).transition(fade))
            .text("Wait to leave");
    var native1s = ViewTransition.root().timing(CssDuration.ms(1000), Easing.linear());
    return Compiler.forSite()
        .withDocumentStyles(document ->
            document
                .styles(
                    native1s
                        .mixBlendMode(BlendMode.NORMAL)
                        .outgoing(
                            Animation.of(Keyframes.FADE_OUT, CssDuration.ms(150), Easing.linear())))
                .styles(
                    native1s
                        .during("late")
                        .incoming(
                            Animation.of(Keyframes.FADE_IN, CssDuration.ms(150), Easing.linear())
                                .delay(CssDuration.ms(400)))))
        .compile(
            SiteDefinition.of(
                SiteRoute.of(
                    "/",
                    PageDocument.of(
                        "Motion timing", main().children(h1("Motion timing"), button)))));
  }

  private static TagElement widgets(String mode) {
    var tabs =
        ContentTabs.of("Example")
            .tab("one", "First", p("First panel"))
            .tab("two", "Second", span("!"), p("Second panel"));
    var modal = Modal.of("Details").bodyText("Read this");
    var drawer = Drawer.of("Options").side(Drawer.Side.INLINE_START).body(p("Options panel"));
    var search =
        SearchPalette.of()
            .triggerLabel("Find")
            .item("Guide", "#one", "First result")
            .item("Guide", "#two", "Second result");
    if (mode.equals("plain")) {
      tabs.unstyled();
      modal.unstyled();
      drawer.unstyled();
      search.unstyled();
    } else if (mode.equals("refined")) {
      tabs.scopeStyles(s ->
          s.part(ContentTabs.PANEL, panel -> panel.grid())
              .part(
                  ContentTabs.ICON.whenParent(State.SELECTED),
                  icon -> icon.fontSize(CssLength.px(23)))
              .part(
                  ContentTabs.TAB,
                  tab ->
                      tab.on(
                          State.FOCUS_VISIBLE,
                          f -> f.focusRing(Tokens.TEXT_PRIMARY).outlineOffset(CssLength.px(-3)))));
      modal.scopeStyles(s ->
          s.root(root -> root.grid())
              .part(Modal.TITLE, title -> title.fontSize(CssLength.px(31)))
              .part(Modal.BODY, body -> body.gap(CssLength.px(7)))
              .part(Modal.FOOTER, footer -> footer.pt(CssLength.px(5))));
      drawer.scopeStyles(s ->
          s.root(root -> root.flex())
              .part(Drawer.TITLE, title -> title.fontSize(CssLength.px(31)))
              .part(Drawer.BODY, body -> body.gap(CssLength.px(7)))
              .part(Drawer.HEADER, header -> header.pt(CssLength.px(5))));
      search.scopeStyles(s -> s.part(SearchPalette.AUTHORED_RESULT, link -> link.grid()));
    }
    return main(
            h1("Widgets"),
            tabs,
            modal.triggerButton("Details"),
            drawer.triggerButton("Options"),
            search.triggerButton(),
            p("One").id(ElementRef.page("one")),
            p("Two").id(ElementRef.page("two")))
        .children(
            Documents.deferred(modal), Documents.deferred(drawer), Documents.deferred(search));
  }

  private static CompiledSite indexedSearch() {
    var palette =
        SearchPalette.of()
            .triggerLabel("Search")
            .index("search-index.json")
            .resultContent(result -> span("Local " + result.item().title()))
            .scopeStyles(s ->
                s.part(SearchPalette.AUTHORED_RESULT, link -> link.fontSize(CssLength.px(19)))
                    .part(SearchPalette.INDEXED_RESULT, link -> link.fontSize(CssLength.px(21))))
            .item("Pages", "/", "Fallback");
    var body =
        main()
            .children(
                palette.triggerButton(),
                p("Installation overview"),
                Section.of("setup", "Installation")
                    .children(p("Enable café mode for <widgets>."), p("Restart the app.")),
                Section.of("settings", "Settings")
                    .children(
                        p("Configure shortcuts."),
                        p("Restart the app."),
                        ContentTabs.of("System")
                            .tab("linux", "Linux", p("Nothing else to do."))
                            .tab("macos", "macOS", p("Then re-sign the app."))))
            .child(Documents.deferred(palette, 10));
    var route =
        SiteRoute.of("/", PageDocument.of("Guide", body))
            .withSearch(
                SearchMetadata.of("Guide").withCategory("Docs").withKeywords(List.of("manual")));
    // Results link to the published address, so the site has to know where it is served.
    var address = URI.create("https://example.org/fixtures/indexed/");
    return Compiler.forSite().compile(SiteDefinition.of(route).withBaseUrl(address));
  }

  /// Two independent palettes whose links point at headings on the same page.
  private static TagElement searchPage() {
    var articles =
        SearchPalette.of()
            .triggerLabel("Find articles")
            .unstyled()
            .triggerContent(label -> span(label))
            .resultContent(result -> span("Decorated " + result.item().title()))
            .emptyContent(message -> span("No matches"))
            .footerContent(span("Search articles"))
            .scopeStyles(scope ->
                scope.root(style -> style.grid()).part(SearchPalette.RESULT, style -> style.grid()))
            .item(
                "Guides", SearchPalette.Item.of("#cafe", "Café guide").withDescription("Espresso"))
            .item("Guides", "#tea", "Tea notes");
    var guides =
        SearchPalette.of()
            .triggerLabel("Find guides")
            .item("Guides", "#layout", "Layout guide")
            .item("Guides", "#forms", "Forms guide");
    var content =
        main()
            .children(
                h1("Search examples"),
                articles.triggerButton(),
                guides.triggerButton(),
                tallSection(ElementRef.page("cafe"), "Café guide"),
                tallSection(ElementRef.page("tea"), "Tea notes"),
                tallSection(ElementRef.page("layout"), "Layout guide"),
                tallSection(ElementRef.page("forms"), "Forms guide"));
    return content.children(Documents.deferred(articles, 10), Documents.deferred(guides, 20));
  }

  /// Tabs, a carousel and a start drawer inside right-to-left content.
  private static TagElement rtlPage() {
    var drawer =
        Drawer.of("Filters")
            .scopeId("filters")
            .side(Drawer.Side.INLINE_START)
            .body(p("Status, owner and region."));
    var carousel = Carousel.of("Highlights").scopeId("highlights");
    for (var i = 1; i <= 5; i++) {
      carousel.slide("Slide " + i, "Highlight number " + i + ".");
    }
    var content =
        main()
            .attr("dir", "rtl")
            .children(
                h1("Right to left"),
                ContentTabs.of("Stages")
                    .scopeId("stages")
                    .tab("first", "First", p("First stage."))
                    .tab("second", "Second", p("Second stage."))
                    .tab("third", "Third", p("Third stage.")),
                h2("Highlights"),
                carousel,
                drawer.triggerButton("Open filters"),
                drawer);
    return content;
  }

  /// Tabs selected by hand, two overlapping tooltips, and a carousel per direction with its own
  /// buttons.
  private static TagElement controlsPage() {
    var content =
        main()
            .children(
                h1("External controls"),
                ContentTabs.of("Regions")
                    .activation(ContentTabs.Activation.MANUAL)
                    .tab("lisbon", "Lisbon", p("Lisbon is healthy."))
                    .disabledTab("oslo", "Oslo", p("Oslo is not open yet."))
                    .tab("quito", "Quito", p("Quito is degraded.")),
                Button.of("Restart").tooltip(tip -> tip.text("Stops running jobs")),
                Button.of("Archive").tooltip(tip -> tip.text("Keeps the data")));
    for (var direction : List.of("ltr", "rtl")) {
      var carousel = Carousel.of("Photos " + direction).scopeId("photos-" + direction);
      for (var i = 1; i <= 5; i++) {
        carousel.slide("Photo " + i, "Taken on day " + i + ".");
      }
      content.child(
          section()
              .attr("dir", direction)
              .children(h2("Photos"), carousel.previousButton(), carousel.nextButton(), carousel));
    }
    return content;
  }

  /// Links to headings whose ids hold `#`, `%`, non-ASCII letters and dots, a field whose control
  /// has a dotted id and a tooltip, and a link back to the top.
  private static TagElement idsPage() {
    var refs = UNUSUAL_IDS.stream().map(ElementRef::page).toList();
    var links = ul();
    for (var i = 0; i < refs.size(); i++) {
      links.child(li(a(refs.get(i), "Go to " + UNUSUAL_IDS.get(i))));
    }
    var content =
        main()
            .children(
                h1("Fragment links"),
                Field.of(
                    "Contact email",
                    Forms.input("contact", InputType.EMAIL)
                        .id(ElementRef.page("contact.email"))
                        .tooltip(tip -> tip.text("A work address is best"))),
                links);
    for (var i = 0; i < refs.size(); i++) {
      content.child(tallSection(refs.get(i), UNUSUAL_IDS.get(i) + " section"));
    }
    content.child(p(a("#top", "Back to top")));
    return content;
  }

  /// The same card and field, compiled once per density.
  private static TagElement densityPage() {
    return main()
        .children(
            h1("Density"),
            Card.of("Release")
                .headingLevel(2)
                .bodyText("Ready to publish.")
                .actions(Button.of("Publish")),
            Field.of("Release name", Forms.input("release", InputType.TEXT)),
            section()
                .theme(Theme.defaults().with(Tokens.DENSITY, CssNumber.of(0.5)))
                .children(
                    Button.of("Preview"),
                    section().theme(Theme.defaults()).child(Button.of("Reset density"))),
            Button.of("Cancel"));
  }

  private static TagElement tallSection(ElementRef ref, String title) {
    return section()
        .minBlockSize(CssLength.dvh(120))
        .children(h2().id(ref).text(title), div().child(p("Section " + title + ".")));
  }
}
