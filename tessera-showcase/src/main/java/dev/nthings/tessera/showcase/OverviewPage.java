package dev.nthings.tessera.showcase;

import static dev.nthings.tessera.components.TableGrid.body;
import static dev.nthings.tessera.components.TableGrid.columnHeader;
import static dev.nthings.tessera.components.TableGrid.data;
import static dev.nthings.tessera.components.TableGrid.head;
import static dev.nthings.tessera.components.TableGrid.row;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.p;

import dev.nthings.tessera.components.Card;
import dev.nthings.tessera.components.CodeBlock;
import dev.nthings.tessera.components.ContentTabs;
import dev.nthings.tessera.components.DataTable;
import dev.nthings.tessera.components.DescriptionList;
import dev.nthings.tessera.components.Grid;
import dev.nthings.tessera.components.Image;
import dev.nthings.tessera.components.Section;
import dev.nthings.tessera.components.Size;
import dev.nthings.tessera.components.TableGrid;
import dev.nthings.tessera.core.Element;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Layout;
import dev.nthings.tessera.css.TextWrap;
import dev.nthings.tessera.css.TransitionKey;
import java.util.ArrayList;
import java.util.List;

/// Landing page: pitch, area cards, compiler pipeline and build-time guarantees.
final class OverviewPage {

  static final TransitionKey DOCS_HERO = TransitionKey.of("docs-hero", "hero-morph");

  private OverviewPage() {}

  /// The overview, with a card for each of the `areas` pages.
  static Page page(List<Page> areas) {
    return new Page(
        "/",
        "Overview",
        "Declarative HTML & CSS components for JDK 25",
        "Tessera compiles Java component trees into static HTML and layered stylesheets. "
            + "Interactivity comes from the platform — dialogs, popovers, invoker commands, anchor "
            + "positioning, scroll-driven CSS — with automatically bundled search behavior.",
        List.of(),
        content(areas));
  }

  private static Element content(List<Page> areas) {
    var cards = new ArrayList<IntoElement>();
    for (var target : areas) {
      var card =
          Card.of(target.navLabel())
              .headingLevel(2)
              .description(target.demos().size() + " demos")
              .bodyText(target.summary())
              .stretchedLink(target.path());
      if (target.path().equals(DocsPage.PATH)) {
        card.media(
            Image.of(Art.DOCS_BANNER, "Documentation page banner")
                .dimensions(600, 240)
                .element(img -> img.transitionKey(DOCS_HERO)));
      }
      cards.add(card);
    }

    var pipeline =
        ContentTabs.of("Compiler phases")
            .scopeId("pipeline")
            .scopeStyles(ShowcaseTabs.RECIPE.resolve(ShowcaseTabs.Look.PILL, Size.SM))
            .tab(
                "expand",
                "1. Expand",
                p().textWrap(TextWrap.PRETTY)
                    .text(
                        "Expands Component and Scope trees with an explicit context,"
                            + " binds ElementRefs to scoped DOM ids, and interns every style"
                            + " into content-hashed utility classes."))
            .tab(
                "link",
                "2. Link",
                p().textWrap(TextWrap.PRETTY)
                    .text(
                        "Resolves late elements (tables of contents, endnotes), fragments and"
                            + " id references such as for, commandfor and aria-*."))
            .tab(
                "validate",
                "3. Validate",
                p().textWrap(TextWrap.PRETTY)
                    .text(
                        "Rejects inaccessible markup, dangling invokers, duplicate ids and"
                            + " broken #fragment links before any HTML is written."))
            .tab(
                "emit",
                "4. Emit",
                p().textWrap(TextWrap.PRETTY)
                    .text(
                        "Writes OWASP-encoded HTML and one deduplicated stylesheet ordered by"
                            + " cascade layer, shared by every page of the site."));

    var guarantees =
        DescriptionList.of()
            .term("Accessibility", "Labelled buttons and links, alt text, CLS-safe images")
            .term("Id integrity", "Every commandfor, for and aria-* reference resolves")
            .term("Links", "Same-page and cross-route #fragments exist")
            .term("Reproducible", "Deterministic ids and class names; byte-identical builds");

    var features =
        DataTable.of(
            "Platform features behind the components",
            TableGrid.of(
                head(row(columnHeader("Feature"), columnHeader("Used by"))),
                body(
                    row(data("@scope, @layer, @container"), data("Every component")),
                    row(
                        data("<dialog closedby>, invoker commands"),
                        data("Modal, Drawer, Search palette")),
                    row(
                        data("popover, anchor positioning"),
                        data("Dropdown, tooltips, form hints")),
                    row(data("::scroll-marker, ::scroll-button()"), data("Carousel")),
                    row(data("scroll-target-group, :target-current"), data("Table of contents")),
                    row(data("appearance: base-select, field-sizing"), data("Forms")),
                    row(
                        data("Cross-document view transitions, speculation rules"),
                        data("Site navigation")))));

    return div()
        .styles(Layout.stack(CssLength.rem(2.5)))
        .children(
            Grid.autoFit(CssLength.rem(18)).gap(CssLength.rem(1.25)).children(cards),
            Section.of("how-it-compiles", "How it compiles")
                .children(
                    CodeBlock.ofLines(
                            "var page = PageDocument.of(\"Hello\",",
                            "    main(h1(\"Hello\").textWrap(TextWrap.BALANCE),",
                            "        Callout.of(Callout.Kind.TIP, \"Rendered without"
                                + " JavaScript\"))",
                            "        .p(rem(2)));",
                            "",
                            "CompiledPage out = Compiler.forPage().compile(page); // html + css")
                        .filename("Hello.java")
                        .language("java"),
                    pipeline),
            Section.of("build-checks", "Checked at build time").child(guarantees),
            Section.of("platform-features", "Platform features").child(features));
  }
}
