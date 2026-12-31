package dev.nthings.tessera.showcase;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.p;

import dev.nthings.tessera.components.Image;
import dev.nthings.tessera.components.ImageSources;
import dev.nthings.tessera.components.Picture;
import dev.nthings.tessera.components.StepList;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Layout;
import dev.nthings.tessera.css.TextWrap;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.components.DocLayout;
import dev.nthings.tessera.document.components.Footnote;
import dev.nthings.tessera.document.components.Footnotes;
import dev.nthings.tessera.document.components.HeroImage;
import dev.nthings.tessera.document.components.TableOfContents;
import java.util.ArrayList;
import java.util.List;

/// Documentation primitives: hero image, scroll-spy table of contents, footnotes, and steps.
final class DocsPage {

  static final String PATH = "/docs/";

  private DocsPage() {}

  static Page page() {
    var demos = List.of(heroImage(), tableOfContents(), footnotes(), steps());
    return new Page(
        PATH,
        "Docs",
        "Documentation primitives",
        "Everything a documentation page needs: an LCP-optimized hero, a table of contents that "
            + "tracks the visible section, numbered footnotes with hover previews, and steps.",
        demos,
        content(demos));
  }

  private static DocumentContent content(List<Demo> demos) {
    var compact =
        Image.of(Art.DOCS_COMPACT, "Tessera documentation banner")
            .dimensions(480, 320)
            .element(img -> img.transitionKey(OverviewPage.DOCS_HERO))
            .inlineSize(CssLength.pct(100))
            .rounded(CssLength.rem(0.75))
            .border(Border.hairline(Tokens.BORDER_SUBTLE));
    var wide =
        ImageSources.widths(
            "(min-width: 60rem) 45vw, 100vw",
            new ImageSources.Width(Art.DOCS_SMALL, 480),
            new ImageSources.Width(Art.DOCS_BANNER, 1200));
    var hero = HeroImage.of(Picture.of(compact).at(640, 1200, 480, wide));
    var sections = new ArrayList<DocumentContent>(demos);
    sections.add(Footnotes.of().title("Notes"));
    var outline =
        TableOfContents.of("On this page")
            .scopeStyles(s -> s.part(TableOfContents.CURRENT, link -> link.underline()));
    return DocumentElement.of(
        div().styles(Layout.stack(CssLength.rem(2))),
        hero,
        DocLayout.of().children(sections).tableOfContents(outline));
  }

  private static Demo heroImage() {
    return Demo.of(
            "hero-image",
            "Hero image",
            "The banner above is the page's Largest Contentful Paint candidate: it gets"
                + " fetchpriority=\"high\", a matching preload per viewport range, and it morphs"
                + " from the Docs card on the overview page through a cross-document view"
                + " transition.")
        .features("fetchpriority", "<link rel=preload>", "view-transition-name", "@view-transition")
        .example(
            p().textWrap(TextWrap.PRETTY)
                .text(
                    "Images must declare dimensions or an aspect-ratio — the compiler rejects "
                        + "images that would cause layout shift. One hero per page is enforced."))
        .code(
            "var compact = Image.of(detail, \"Docs banner\").dimensions(480, 320);",
            "var wide = ImageSources.widths(\"(min-width: 60rem) 45vw, 100vw\",",
            "    new ImageSources.Width(small, 480), new ImageSources.Width(src, 1200));",
            "HeroImage.of(Picture.of(compact).at(640, 1200, 480, wide));");
  }

  private static Demo tableOfContents() {
    return Demo.of(
            "table-of-contents",
            "Scroll-spy table of contents",
            "The 'On this page' rail lists every heading collected into the page outline. It is"
                + " resolved after layout, so it may appear anywhere, and it highlights the section"
                + " in view with :target-current.")
        .features("scroll-target-group: auto", ":target-current", "position: sticky", "<details>")
        .example(
            p().textWrap(TextWrap.PRETTY)
                .text(
                    "Scroll this page and watch the highlighted entry follow along. The rail "
                        + "collapses like any <details> element."))
        .code(
            "var outline = TableOfContents.of(\"On this page\")",
            "    .scopeStyles(s -> s.part(TableOfContents.CURRENT, link -> link.underline()));",
            "DocLayout.of(Section.of(\"intro\", \"Introduction\")).tableOfContents(outline);");
  }

  private static Demo footnotes() {
    return Demo.of(
            "footnotes",
            "Footnotes",
            "Notes are numbered by their first reference and previewed on hover. Repeated"
                + " references share one endnote with separate backlinks. The list is placed where"
                + " the page asks for it — or appended automatically.")
        .features("popover=\"hint\"", "role=\"doc-noteref\"", "role=\"doc-endnotes\"", ":target")
        .example(footnoteExample())
        .code(
            "var engine = Footnote.of(\"latest Chromium and Firefox.\").id(\"engine\");",
            "DocumentElement.of(p(\"Tessera targets the latest Chromium and Firefox\"))",
            "    .child(engine.reference()).text(\". Examples follow it too\")",
            "    .child(engine.reference());",
            "Footnotes.of().title(\"Notes\"); // optional: placement of the list");
  }

  private static DocumentContent footnoteExample() {
    var engine = Footnote.of("latest Chromium and Firefox; no polyfills are shipped.").id("engine");
    var zeroJs =
        Footnote.of(
                "Search includes its JavaScript module; speculation rules are declarative JSON.")
            .id("zero-js");
    return DocumentElement.of(p().textWrap(TextWrap.PRETTY))
        .text("Tessera targets the latest Chromium and Firefox")
        .child(engine.reference())
        .text(" and provides script-free native controls")
        .child(zeroJs.reference())
        .text(". The same browser requirements apply to the embedded examples")
        .child(engine.reference())
        .text(".");
  }

  private static Demo steps() {
    return Demo.of(
            "steps", "Steps", "Numbered procedures whose markers deepen in tone as they progress.")
        .features("sibling-index()", "sibling-count()", "counter()")
        .example(
            StepList.of(
                    "Run ./mvnw verify",
                    "Run tessera build",
                    "Upload target/site to any static host")
                .scopeId("publish-steps"))
        .code("StepList.of(\"Run ./mvnw verify\", \"Run tessera build\", \"Upload\");");
  }
}
