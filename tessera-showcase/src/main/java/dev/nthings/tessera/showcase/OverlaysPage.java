package dev.nthings.tessera.showcase;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.core.Elements.text;

import dev.nthings.tessera.components.Button;
import dev.nthings.tessera.components.Drawer;
import dev.nthings.tessera.components.Formatting;
import dev.nthings.tessera.components.Lists;
import dev.nthings.tessera.components.Modal;
import dev.nthings.tessera.core.BuiltinCommand;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.PopoverMode;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.TextWrap;
import dev.nthings.tessera.document.Documents;

/// Modal dialogs, drawers, popovers, tooltips, and the search palette.
final class OverlaysPage {

  private OverlaysPage() {}

  static Page page() {
    return Page.ofDemos(
        "/overlays/",
        "Overlays",
        "Overlays & top layer",
        "Dialogs, drawers, popovers and tooltips rendered in the browser's top layer, opened by "
            + "declarative invoker commands and animated in and out with @starting-style.",
        modal(),
        drawer(),
        popover(),
        tooltip(),
        searchPalette());
  }

  private static Demo modal() {
    var modal =
        Modal.of("Publish release?")
            .scopeId("publish")
            .description("A native <dialog> opened with command=\"show-modal\".")
            .bodyText(
                "Press Escape or click the backdrop to dismiss — closedby=\"any\" handles both.")
            .closeLabel("Got it");
    return Demo.of(
            "modal",
            "Modal dialog",
            "A modal <dialog> with light dismiss. The trigger's commandfor is resolved by the "
                + "compiler to the dialog's scoped id.")
        .features(
            "command=\"show-modal\"", "<dialog closedby=\"any\">", "@starting-style", "::backdrop")
        .example(div(modal.triggerButton("Open modal")), Documents.deferred(modal, 10))
        .code(
            "var modal = Modal.of(\"Publish release?\").scopeId(\"publish\").closeLabel(\"Got"
                + " it\");",
            "modal.triggerButton(\"Open modal\");",
            "Documents.deferred(modal, 10);");
  }

  private static Demo drawer() {
    var start =
        Drawer.of("Filters")
            .scopeId("demo-drawer-start")
            .side(Drawer.Side.INLINE_START)
            .description("Slides in from the start edge")
            .body(Lists.bullets("Status", "Owner", "Region"));
    var end =
        Drawer.of("Details")
            .scopeId("demo-drawer-end")
            .description("Slides in from the end edge")
            .body(p("Drawers are modal dialogs docked to an edge."));
    return Demo.of(
            "drawer",
            "Drawer",
            "Edge-docked dialogs that slide in with translate transitions and allow-discrete.")
        .features("transition-behavior: allow-discrete", "overlay", "translate")
        .example(
            div()
                .flex()
                .flexWrap()
                .gap(CssLength.rem(0.75))
                .children(
                    start.triggerButton("Open start drawer"), end.triggerButton("Open end drawer")),
            Documents.deferred(start, 10),
            Documents.deferred(end, 10))
        .code(
            "var drawer = Drawer.of(\"Filters\").side(Drawer.Side.INLINE_START);",
            "drawer.triggerButton(\"Open filters\");",
            "Documents.deferred(drawer, 10);");
  }

  private static Demo popover() {
    var panel = ElementRef.scoped("panel");
    return Demo.of(
            "popover",
            "Popover",
            "Any element can become a light-dismiss popover. The button references it through an "
                + "ElementRef, so the id link is checked at compile time.")
        .features("popover=\"auto\"", "command=\"toggle-popover\"", "ElementRef")
        .example(
            Button.of("Toggle popover").command(panel, BuiltinCommand.TOGGLE_POPOVER),
            Demo.surface(
                    div().id(panel).popover(PopoverMode.AUTO).p(CssLength.rem(1)),
                    CssLength.rem(0.75))
                .text("Click outside or press Escape to close."))
        .code(
            "var panel = ElementRef.scoped(\"panel\");",
            "Button.of(\"Toggle popover\").command(panel, BuiltinCommand.TOGGLE_POPOVER);",
            "div().id(panel).popover(PopoverMode.AUTO).text(\"…\");");
  }

  private static Demo tooltip() {
    return Demo.of(
            "tooltip",
            "Tooltip",
            "Hover or focus the button: a hint popover describes it, "
                + "anchored above the button and flipped when space runs out.")
        .features("aria-describedby", "popover=\"hint\"", "position-try-fallbacks")
        .example(Button.of("Hover me").tooltip(Demo.tooltip("Saved 2 minutes ago")))
        .code("Button.of(\"Hover me\").tooltip(tip -> tip.text(\"Saved 2 minutes ago\"));");
  }

  private static Demo searchPalette() {
    return Demo.of(
            "search-palette",
            "Search palette",
            "The header's search button opens a command palette dialog with grouped results and "
                + "live filtering and keyboard selection inside a <search> landmark.")
        .features("<search>", "automatic ES module", "aria-keyshortcuts", "<dialog>")
        .example(
            p().textWrap(TextWrap.PRETTY)
                .children(
                    Formatting.inlineCode("Search"),
                    text(" in the header, or press "),
                    Formatting.keybinding("Ctrl+K"),
                    text(" (or "),
                    Formatting.keybinding("⌘K"),
                    text(" on a Mac, or "),
                    Formatting.keybinding("/"),
                    text("). Every page and demo on this site is indexed.")))
        .code(
            "var search = SearchPalette.of().placeholder(\"Search…\").triggerLabel(\"Search\")",
            "    .item(\"Pages\", \"/forms/\", \"Forms\");",
            "DocumentElement.of(header(search.triggerButton()), Documents.deferred(search, 30));");
  }
}
