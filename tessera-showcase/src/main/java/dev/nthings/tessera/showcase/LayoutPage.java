package dev.nthings.tessera.showcase;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.h2;
import static dev.nthings.tessera.core.Elements.h3;
import static dev.nthings.tessera.core.Elements.img;
import static dev.nthings.tessera.core.Elements.mark;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.core.Elements.s;
import static dev.nthings.tessera.core.Elements.section;
import static dev.nthings.tessera.core.Elements.text;
import static dev.nthings.tessera.core.Elements.u;
import static dev.nthings.tessera.css.Layout.center;
import static dev.nthings.tessera.css.Layout.cluster;
import static dev.nthings.tessera.css.Layout.sidebar;
import static dev.nthings.tessera.css.Layout.stack;
import static dev.nthings.tessera.css.Layout.switcher;

import dev.nthings.tessera.components.Badge;
import dev.nthings.tessera.components.Button;
import dev.nthings.tessera.components.Callout;
import dev.nthings.tessera.components.Card;
import dev.nthings.tessera.components.CardGrid;
import dev.nthings.tessera.components.DescriptionList;
import dev.nthings.tessera.components.Formatting;
import dev.nthings.tessera.components.Grid;
import dev.nthings.tessera.components.Image;
import dev.nthings.tessera.components.ImageSources;
import dev.nthings.tessera.components.Lists;
import dev.nthings.tessera.components.Prose;
import dev.nthings.tessera.components.Section;
import dev.nthings.tessera.components.StepList;
import dev.nthings.tessera.components.Variant;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Background;
import dev.nthings.tessera.css.Breakpoints;
import dev.nthings.tessera.css.Container;
import dev.nthings.tessera.css.ContentFrame.Edge;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssImage;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.FluidRange;
import dev.nthings.tessera.css.GridAreas;
import dev.nthings.tessera.css.GridTemplate;
import dev.nthings.tessera.css.GridTrack;
import dev.nthings.tessera.css.ImageFocus;
import dev.nthings.tessera.css.ImageLayer;
import dev.nthings.tessera.css.Layout;
import dev.nthings.tessera.css.MaskComposite;
import dev.nthings.tessera.css.Media;
import dev.nthings.tessera.css.NamedTracks;
import dev.nthings.tessera.css.Overflow;
import dev.nthings.tessera.css.Resize;
import dev.nthings.tessera.css.ResponsiveGrid;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.TextWrap;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.Tone;
import dev.nthings.tessera.css.TrackList;
import dev.nthings.tessera.css.UnderlineStyle;

/// Grids, cards, prose, lists, callouts, and inline formatting.
final class LayoutPage {

  private LayoutPage() {}

  static Page page() {
    return Page.ofDemos(
        "/layout",
        "Layout",
        "Layout & content",
        "Responsive grids and cards that adapt to their container, editorial prose, semantic lists, "
            + "callouts, badges, and inline formatting.",
        grid(),
        namedTracks(),
        areas(),
        breakpoints(),
        responsiveGrid(),
        fluidRange(),
        contentFrame(),
        imageFocus(),
        decoration(),
        cards(),
        prose(),
        lists(),
        callouts(),
        badges(),
        intrinsic(),
        formatting());
  }

  private static Demo decoration() {
    var dots =
        CssImage.radialGradient(
            new CssImage.Stop(CssColor.currentColor(), CssLength.px(1)),
            new CssImage.Stop(CssColor.transparent(), CssLength.px(1.5)));
    var pattern =
        ImageLayer.of(dots)
            .size(CssLength.rem(1), CssLength.rem(1))
            .repeat(ImageLayer.Repeat.REPEAT);
    var indigo = CssColor.srgb(0x7557e8);
    var rim =
        CssImage.conicGradient(
            45,
            new CssImage.AngularStop(indigo, 0),
            new CssImage.AngularStop(CssColor.srgb(0x24cfad), 180),
            new CssImage.AngularStop(indigo, 360));
    var solid = ImageLayer.of(CssImage.solid(CssColor.white()));
    return Demo.of("decorations", "Decorative layers")
        .summary(
            "The link has a dotted backdrop and a masked gradient rim. Hover or focus the link to strengthen the pattern.")
        .features("::before", "::after", "mask-composite", "isolation")
        .example(
            a("/docs/", "Open documentation")
                .block()
                .p(Tokens.SPACE_5)
                .rounded(Tokens.RADIUS_XL)
                .styles(
                    Layout.backdrop(s ->
                        s.background(Background.over(CssColor.transparent(), pattern))
                            .opacity(0.12)))
                .styles(
                    Layout.overlay(s ->
                        s.rounded(Tokens.RADIUS_XL)
                            .p(CssLength.px(3))
                            .backgroundImage(rim)
                            .mask(solid.box(ImageLayer.Box.CONTENT_BOX), solid)
                            .maskComposite(MaskComposite.EXCLUDE)))
                .on(State.HOVER, h -> h.before(s -> s.opacity(0.25)))
                .on(State.FOCUS_VISIBLE, h -> h.before(s -> s.opacity(0.25)))
                .on(Media.FORCED_COLORS, h -> h.after(s -> s.hidden())))
        .code(
            "link.styles(Layout.backdrop(s -> s.background(Background.over(clear, pattern))))",
            "    .styles(Layout.overlay(s -> s.p(px(3)).backgroundImage(rim)",
            "        .mask(solid.box(ImageLayer.Box.CONTENT_BOX), solid)",
            "        .maskComposite(MaskComposite.EXCLUDE)));");
  }

  private static Demo fluidRange() {
    var range = FluidRange.container(CssLength.px(320), CssLength.px(440), CssLength.px(560));
    var viewport = FluidRange.viewport(CssLength.px(600), CssLength.px(1200));
    return Demo.of("fluid-range", "Fluid type and spacing")
        .summary(
            "Drag the corner to resize the headline and its padding together. The caption follows the window width.")
        .features("clamp()", "cqi", "dvw")
        .example(
            div()
                .container(Container.unnamed(Container.Type.INLINE_SIZE))
                .resize(Resize.HORIZONTAL)
                .overflow(Overflow.HIDDEN)
                .minInlineSize(CssLength.px(220))
                .maxInlineSize(CssLength.pct(100))
                .pb(Tokens.SPACE_4)
                .children(
                    Demo.tile("Coastal light")
                        .fontSize(range.scale(CssLength.px(20), CssLength.px(32), CssLength.px(38)))
                        .px(range.scale(CssLength.px(12), CssLength.px(24), CssLength.px(18))),
                    p().text("Notes from the shore")
                        .fontSize(viewport.scale(CssLength.px(14), CssLength.px(18)))))
        .code(
            "var range = FluidRange.container(px(320), px(440), px(560));",
            "title.fontSize(range.scale(px(20), px(32), px(38)))",
            "    .px(range.scale(px(12), px(24), px(18)));",
            "caption.fontSize(FluidRange.viewport(px(600), px(1200)).scale(px(14), px(18)));");
  }

  private static Demo contentFrame() {
    var inset =
        FluidRange.container(CssLength.px(320), CssLength.px(560))
            .scale(CssLength.px(16), CssLength.px(28));
    var page = Layout.frame(CssLength.px(260), CssLength.px(460), inset);
    return Demo.of("content-frame", "Content frame")
        .summary(
            "Resize the frame. The map widens beyond the text, the panorama reaches the end edge and the inset caption stays aligned with the opening.")
        .features("named grid lines", "subgrid", "cqi")
        .example(
            div()
                .container(Container.unnamed(Container.Type.INLINE_SIZE))
                .resize(Resize.HORIZONTAL)
                .overflow(Overflow.HIDDEN)
                .minInlineSize(CssLength.px(220))
                .maxInlineSize(CssLength.pct(100))
                .pb(Tokens.SPACE_4)
                .child(
                    div()
                        .styles(page)
                        .rowGap(Tokens.SPACE_2)
                        .children(
                            Demo.tile("Opening paragraph").styles(page.content()),
                            Demo.tile("Trail map").styles(page.wide()),
                            Demo.tile("Ridge panorama").styles(page.span(Edge.CONTENT, Edge.FULL)),
                            img(Art.MEDIA_BANNER, "Wide banner")
                                .dimensions(200, 80)
                                .styles(page.span(Edge.CONTENT, Edge.FULL))
                                .inlineSize(CssLength.pct(100)),
                            div()
                                .styles(page.band())
                                .bg(Tokens.SURFACE_SUBTLE)
                                .py(Tokens.SPACE_2)
                                .child(Demo.tile("Inset caption").styles(page.content())))))
        .code(
            "var inset = FluidRange.container(px(320), px(560)).scale(px(16), px(28));",
            "var page = Layout.frame(px(260), px(460), inset);",
            "article().styles(page).rowGap(Tokens.SPACE_2).children(",
            "    intro.styles(page.content()), map.styles(page.wide()),",
            "    photo.styles(page.span(Edge.CONTENT, Edge.FULL)).inlineSize(pct(100)),",
            "    section().styles(page.band()).child(caption.styles(page.content())));");
  }

  private static Demo imageFocus() {
    var frame = Container.named("headland", Container.Type.INLINE_SIZE);
    var lantern = new ImageFocus(1080, 600, 720, 210);
    return Demo.of("image-focus", "Image focus")
        .summary(
            "Drag the corner across 480px. The lantern stays in view as the image switches between a square and a panorama.")
        .features("aspect-ratio", "object-fit", "object-position")
        .example(
            div()
                .container(frame)
                .resize(Resize.HORIZONTAL)
                .overflow(Overflow.HIDDEN)
                .minInlineSize(CssLength.px(180))
                .maxInlineSize(CssLength.pct(100))
                .pb(Tokens.SPACE_4)
                .child(
                    Image.of(Art.COAST, "Lighthouse at dusk")
                        .sources(
                            ImageSources.widths(
                                "min(180vw - 250px, 864px)",
                                new ImageSources.Width(Art.COAST_SMALL, 540),
                                new ImageSources.Width(Art.COAST, 1080)))
                        .element(img ->
                            img.styles(lantern.crop(1, 1))
                                .on(frame.atLeast(CssLength.px(480)), lantern.crop(3, 1)))))
        .code(
            "var lantern = new ImageFocus(1080, 600, 720, 210);",
            "// The square crop draws the 1080 by 600 source 1.8 times wider than its box.",
            "Image.of(src, alt)",
            "    .sources(ImageSources.widths(\"min(180vw - 250px, 864px)\",",
            "        new ImageSources.Width(small, 540), new ImageSources.Width(src, 1080)))",
            "    .element(img -> img.styles(lantern.crop(1, 1))",
            "        .on(frame.atLeast(px(480)), lantern.crop(3, 1)));");
  }

  private static Demo grid() {
    return Demo.of("grid", "Grid")
        .summary(
            "Auto-fit grids reflow without media queries; fixed grids place cells with column and "
                + "row spans.")
        .features(
            "grid-template-columns: repeat(auto-fit, minmax(min(100%, …), 1fr))",
            "grid-column: span")
        .example(
            Grid.autoFit(
                    CssLength.rem(10),
                    Demo.tile("One"),
                    Demo.tile("Two"),
                    Demo.tile("Three"),
                    Demo.tile("Four"))
                .gap(CssLength.rem(0.75)),
            Grid.columns(
                    3,
                    Grid.cell(2, 1, Demo.tile("Span 2 columns")),
                    Grid.cell(1, 2, Demo.tile("Span 2 rows")),
                    Demo.tile("Cell"),
                    Demo.tile("Cell"))
                .gap(CssLength.rem(0.75)))
        .code(
            "Grid.autoFit(rem(10), a, b, c, d).gap(rem(0.75));",
            "Grid.columns(3, Grid.cell(2, 1, wide), Grid.cell(1, 2, tall), c, d).gap(rem(0.75));");
  }

  private static Demo namedTracks() {
    var columns =
        NamedTracks.of("project", GridTrack.flexible())
            .then("build", GridTrack.flexible())
            .then("test", GridTrack.flexible());
    return Demo.of("named-tracks", "Named tracks")
        .summary(
            "The result spans both checks. The columns share a boundary even as the grid resizes.")
        .features("named grid lines", "grid-column")
        .example(
            div()
                .grid()
                .gridColumns(columns)
                .gap(Tokens.SPACE_2)
                .overflowWrapAnywhere()
                .children(
                    Demo.tile("Project").gridColumn(columns.track("project")),
                    Demo.tile("Build").gridColumn(columns.track("build")),
                    Demo.tile("Test").gridColumn(columns.track("test")),
                    Demo.tile("Release").gridColumn(columns.track("project")),
                    Demo.tile("All checks passed").gridColumn(columns.span("build", "test"))))
        .code(
            "var columns = NamedTracks.of(\"project\", GridTrack.flexible())",
            "    .then(\"build\", GridTrack.flexible()).then(\"test\", GridTrack.flexible());",
            "grid.gridColumns(columns);",
            "result.gridColumn(columns.span(\"build\", \"test\"));");
  }

  private enum Density {
    STACKED,
    PAIRED,
    ROW
  }

  private static Demo breakpoints() {
    var frame = Container.named("stages", Container.Type.INLINE_SIZE);
    var sizes =
        Breakpoints.of(frame, Density.STACKED)
            .at(CssLength.px(360), Density.PAIRED)
            .at(CssLength.px(540), Density.ROW);
    return Demo.of("breakpoints", "Named breakpoints")
        .summary(
            "The publishing stages use one, two or three columns according to the width of this panel.")
        .features("@container", "grid-template-columns")
        .example(
            div()
                .container(frame)
                .child(
                    div()
                        .grid()
                        .gap(Tokens.SPACE_2)
                        .responsive(
                            sizes,
                            (mode, s) ->
                                s.gridColumns(
                                    TrackList.equal(
                                        switch (mode) {
                                          case STACKED -> 1;
                                          case PAIRED -> 2;
                                          case ROW -> 3;
                                        })))
                        .children(
                            Demo.tile("Draft copy"),
                            Demo.tile("Review edits"),
                            Demo.tile("Publish issue"))))
        .code(
            "var sizes = Breakpoints.of(frame, Density.STACKED)",
            "    .at(px(360), Density.PAIRED).at(px(540), Density.ROW);",
            "div().grid().responsive(sizes, (mode, s) ->",
            "    s.gridColumns(TrackList.equal(switch (mode) {",
            "      case STACKED -> 1;",
            "      case PAIRED -> 2;",
            "      case ROW -> 3;",
            "    })));");
  }

  private enum Edition {
    COMPACT,
    SPLIT,
    FULL
  }

  private static Demo responsiveGrid() {
    var frame = Container.named("report", Container.Type.INLINE_SIZE);
    var sizes =
        Breakpoints.of(frame, Edition.COMPACT)
            .at(CssLength.px(360), Edition.SPLIT)
            .at(CssLength.px(580), Edition.FULL);
    var layout =
        ResponsiveGrid.of(
            sizes,
            mode ->
                switch (mode) {
                  case COMPACT -> GridTemplate.of("story", "notes").omit("more");
                  case SPLIT ->
                      GridTemplate.of("story notes")
                          .columns(GridTrack.flexible(), CssLength.px(128))
                          .omit("more");
                  case FULL ->
                      GridTemplate.of("story more", "notes more")
                          .columns(GridTrack.flexible(), CssLength.px(168))
                          .rows(CssLength.px(96), CssLength.auto());
                });
    return Demo.of("responsive-grid", "Responsive grid")
        .summary(
            "Drag the lower corner. Photo notes move beside the report at 360px. At 580px a related stories panel spans both rows.")
        .features("grid-template-areas", "@container", "resize")
        .example(
            div()
                .container(frame)
                .resize(Resize.HORIZONTAL)
                .overflow(Overflow.HIDDEN)
                .minInlineSize(CssLength.rem(12))
                .maxInlineSize(CssLength.pct(100))
                .pb(Tokens.SPACE_4)
                .child(
                    div()
                        .styles(layout)
                        .gap(Tokens.SPACE_2)
                        .children(
                            Demo.tile("Field report").styles(layout.area("story")),
                            Demo.tile("Photo notes").styles(layout.area("notes")),
                            Demo.tile("More stories").flex().styles(layout.area("more")))))
        .code(
            "var layout = ResponsiveGrid.of(sizes, mode -> switch (mode) {",
            "  case COMPACT -> GridTemplate.of(\"story\", \"notes\").omit(\"more\");",
            "  case SPLIT -> GridTemplate.of(\"story notes\")",
            "      .columns(GridTrack.flexible(), px(128)).omit(\"more\");",
            "  case FULL -> GridTemplate.of(\"story more\", \"notes more\")",
            "      .columns(GridTrack.flexible(), px(168)).rows(px(96), CssLength.auto());",
            "});",
            "div().styles(layout).children(story.styles(layout.area(\"story\")),",
            "    notes.styles(layout.area(\"notes\")), more.styles(layout.area(\"more\")));");
  }

  private static Demo areas() {
    var frame = Container.named("edition", Container.Type.INLINE_SIZE);
    var wide = GridAreas.of("cover story", "cover credits");
    var narrow = wide.reflow("cover", "story", "credits");
    return Demo.of("grid-areas", "Grid areas")
        .summary(
            "The cover spans both rows when the edition has room. The same three elements stack in a narrow column.")
        .features("grid-template-areas", "@container")
        .example(
            div()
                .container(frame)
                .child(
                    div()
                        .grid()
                        .gridAreas(wide)
                        .gap(Tokens.SPACE_2)
                        .on(frame.below(CssLength.rem(30)), s -> s.gridAreas(narrow))
                        .children(
                            Demo.tile("Cover art").styles(wide.area("cover")),
                            Demo.tile("Lead story").styles(wide.area("story")),
                            Demo.tile("Contributors").styles(wide.area("credits")))))
        .code(
            "var wide = GridAreas.of(\"cover story\", \"cover credits\");",
            "var narrow = wide.reflow(\"cover\", \"story\", \"credits\");",
            "div().grid().gridAreas(wide)",
            "    .on(frame.below(rem(30)), s -> s.gridAreas(narrow))",
            "    .children(cover.styles(wide.area(\"cover\")), story.styles(wide.area(\"story\")), credits.styles(wide.area(\"credits\")));");
  }

  private static Demo cards() {
    return Demo.of("cards", "Cards")
        .summary(
            "Four-region cards. A stretched link makes the whole card clickable while secondary "
                + "controls stay usable; choice cards wrap a radio or checkbox and restyle on "
                + ":has(:checked). Cards with media switch to a side-by-side layout in wide "
                + "containers.")
        .features("@container", ":has()", "subgrid", "stretched link ::after")
        .example(
            CardGrid.of(
                    CssLength.rem(15),
                    Card.of("Stretched link")
                        .description("Whole card is a link")
                        .bodyText("Click anywhere on this card to open the Data page.")
                        .stretchedLink("/data")
                        .actions(Button.of("Save for later")),
                    Card.of("Release notes")
                        .description("Card with actions")
                        .bodyText(
                            "A longer body that wraps over several lines. The footer still lines "
                                + "up with its neighbours because the cards share subgrid rows.")
                        .actions(Button.of("Read more")),
                    Card.of("Changelog")
                        .description("Card with actions")
                        .bodyText("A short body.")
                        .actions(Button.of("Open")))
                .scopeId("card-variants")
                .gap(CssLength.rem(1)),
            CardGrid.of(
                    CssLength.rem(15),
                    Card.of("Team plan")
                        .description("Choice card (radio)")
                        .bodyText("Selection is styled with :has(> input:checked).")
                        .radio("plan", "team")
                        .checked(),
                    Card.of("Organization plan")
                        .description("Choice card (radio)")
                        .bodyText("Only one plan can be selected.")
                        .radio("plan", "org"))
                .scopeId("plan-choice")
                .gap(CssLength.rem(1)),
            Card.of("Media card")
                .media(Image.of(Art.MEDIA_BANNER, "Media card banner").dimensions(600, 240))
                .description("Container-adaptive")
                .bodyText(
                    "This card switches to media-beside-content once its container is wide enough."))
        .code(
            "Card.of(\"Stretched link\").stretchedLink(\"/data\").actions(Button.of(\"Save\"));",
            "Card.of(\"Team plan\").radio(\"plan\", \"team\").checked();",
            "Card.of(\"Media card\").media(Image.of(src, alt).dimensions(600, 240));");
  }

  private static Demo prose() {
    return Demo.of("prose", "Prose")
        .summary(
            "A measured reading column with balanced headings and pretty-wrapped paragraphs that "
                + "avoid orphans.")
        .features("text-wrap: balance", "text-wrap: pretty", "ch-based measure")
        .surface(Section.Surface.HIGHLIGHT)
        .example(
            Prose.of(
                h2().text("Static output, dynamic platform"),
                p().text(
                        "Every interaction on this site — opening dialogs, toggling popovers, "
                            + "tracking the visible section, sliding carousels — is declared in "
                            + "HTML attributes and CSS. The browser does the rest."),
                section()
                    .children(
                        h3().text("No hydration"),
                        p().text(
                                "Because nothing hydrates, pages are interactive as soon as they "
                                    + "render, and the markup is exactly what the compiler validated.")),
                Card.of("Changelog")
                    .description("Card with actions")
                    .bodyText("Components placed in prose keep their own styles.")))
        .code(
            "Prose.of(h2().text(\"…\"), p().text(\"…\"),",
            "    section().children(h3().text(\"…\"), p().text(\"…\")));");
  }

  private static Demo lists() {
    return Demo.of("lists", "Lists")
        .summary(
            "Bullet, numbered and description lists, plus step lists whose markers are tinted by "
                + "their position using sibling-index() and sibling-count().")
        .features("sibling-index()", "sibling-count()", "counter()", "color-mix()")
        .example(
            Grid.autoFit(
                    CssLength.rem(14),
                    Lists.bullets("Zero JavaScript", "Scoped styles", "Shared stylesheet"),
                    Lists.numbered("Describe", "Compile", "Deploy"),
                    DescriptionList.of()
                        .term("Runtime", "Latest Chromium + Firefox")
                        .term("Language", "Java 25"))
                .gap(CssLength.rem(1.5)),
            StepList.of("Write components", "Compile the site", "Serve static files")
                .scopeId("release-steps"))
        .code(
            "Lists.bullets(\"Zero JavaScript\", \"Scoped styles\");",
            "StepList.of(\"Write\", \"Compile\", \"Serve\");");
  }

  private static Demo callouts() {
    return Demo.of("callouts", "Callouts")
        .summary(
            "Five admonition tones, each an <aside role=\"note\"> tinted from its status token.")
        .features("color-mix(in oklab, …)", "light-dark()", "<aside role=note>")
        .surface(Section.Surface.FLAT)
        .example(
            Callout.of(Callout.Kind.NOTE, "Notes add context the reader may want."),
            Callout.of(Callout.Kind.TIP, "Tips suggest a better way to do something."),
            Callout.of(
                Callout.Kind.IMPORTANT, "Important callouts flag information needed to succeed."),
            Callout.of(Callout.Kind.WARNING, "Warnings point out risks."),
            Callout.of(Callout.Kind.CAUTION, "Cautions mark actions with negative consequences."))
        .code("Callout.of(Callout.Kind.TIP, \"Tips suggest a better way to do something.\");");
  }

  private static Demo badges() {
    return Demo.of("badges", "Badges & pills")
        .summary(
            "Compact semantic labels and pills with adaptive OKLCH tints, status dots, and "
                + "outline/solid variants.")
        .features("OKLCH color-mix", "border-radius: 9999px", "status dots")
        .surface(Section.Surface.FLAT)
        .example(
            badgeRow(
                Badge.of("Neutral"),
                Badge.of("Accent").tone(Tone.ACCENT),
                Badge.of("Success").tone(Tone.SUCCESS),
                Badge.of("Warning").tone(Tone.WARNING),
                Badge.of("Danger").tone(Tone.DANGER),
                Badge.of("Info").tone(Tone.INFO)),
            badgeRow(
                Badge.of("Pill").tone(Tone.ACCENT).variant(Variant.OUTLINE).pill(),
                Badge.of("Live").tone(Tone.SUCCESS).pill().dot(),
                Badge.of("Beta").tone(Tone.WARNING).pill(),
                Badge.of("Critical").tone(Tone.DANGER).variant(Variant.SOLID).pill(),
                Badge.of("v0.1.0").tone(Tone.INFO).pill(),
                Badge.of("Interactive link →").tone(Tone.ACCENT).pill().href("/docs")))
        .code(
            "Badge.of(\"Accent\").tone(Tone.ACCENT);",
            "Badge.of(\"Live\").tone(Tone.SUCCESS).pill().dot();",
            "Badge.of(\"Beta\").tone(Tone.WARNING).variant(Variant.OUTLINE).pill();",
            "Badge.of(\"Link\").tone(Tone.ACCENT).pill().href(\"/docs\");");
  }

  private static TagElement badgeRow(IntoElement... badges) {
    return div().styles(cluster(CssLength.rem(0.5))).children(badges);
  }

  private static Demo intrinsic() {
    var gap = CssLength.px(12);
    var frame = sidebar(CssLength.px(144), CssLength.px(268), gap);
    var steps = switcher(CssLength.px(424), gap);
    return Demo.of("intrinsic", "Intrinsic layouts")
        .summary("Both rows stack when the space inside this example falls below 424 pixels.")
        .features("flex-basis", "flex-wrap", "round()")
        .example(
            div()
                .styles(center(CssLength.rem(42)))
                .styles(stack(gap))
                .children(
                    div()
                        .styles(frame)
                        .children(
                            Demo.tile("Outline").styles(frame.side()),
                            Demo.tile("Chapter notes").styles(frame.content())),
                    div()
                        .styles(steps)
                        .children(
                            Demo.tile("Draft").styles(steps.item()),
                            Demo.tile("Edit").styles(steps.item()),
                            Demo.tile("Print").styles(steps.item()))))
        .code(
            "var frame = Layout.sidebar(px(144), px(268), px(12));",
            "div().styles(frame).children(outline.styles(frame.side()), notes.styles(frame.content()));",
            "var steps = Layout.switcher(px(424), px(12));",
            "div().styles(steps).children(a.styles(steps.item()), b.styles(steps.item()), c.styles(steps.item()));");
  }

  private static Demo formatting() {
    return Demo.of("formatting", "Inline formatting")
        .summary("Semantic inline elements styled with modern text decoration.")
        .features(
            "text-decoration-style: wavy", "text-underline-offset", "<mark> <kbd> <ins> <del>")
        .example(
            p().textWrap(TextWrap.PRETTY)
                .children(
                    text("Text can be "),
                    mark("highlighted").highlight(Tone.ACCENT),
                    text(", "),
                    u("underlined with a wavy line")
                        .underline(UnderlineStyle.WAVY, Tokens.STATUS_WARNING),
                    text(", "),
                    s("struck through").strikethrough(Tokens.TEXT_MUTED),
                    text(", shown as a diff ("),
                    Formatting.deleted("old()"),
                    text(" → "),
                    Formatting.inserted("new()"),
                    text("), set as "),
                    Formatting.inlineCode("inline code"),
                    text(", or a shortcut like "),
                    Formatting.keybinding("Ctrl+K"),
                    text(".")))
        .code(
            "mark(\"highlighted\").highlight(Tone.ACCENT);",
            "u(\"wavy\").underline(UnderlineStyle.WAVY, Tokens.STATUS_WARNING);",
            "Formatting.keybinding(\"Ctrl+K\");");
  }
}
