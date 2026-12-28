package dev.nthings.tessera.browser.example;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveContext;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.browser.LiveSearchPalette;
import dev.nthings.tessera.components.SearchPalette;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import java.time.Duration;

/// A search palette whose results a background sync changes a minute after mounting, and a tooltip
/// on a trigger with a dotted page id that the same sync retires.
final class SearchDemo {
  private boolean synced;

  static BrowserRoot mount(String host) {
    return BrowserRoot.mount(host, new SearchDemo()::view);
  }

  private LiveContent view(LiveContext context) {
    var palette =
        SearchPalette.of()
            .triggerLabel("Find pages")
            .unstyled()
            .triggerContent(Elements::span)
            .resultContent(result -> Elements.span("Decorated " + result.item().title()))
            .scopeStyles(scope -> scope.part(SearchPalette.RESULT, style -> style.grid()));
    if (synced) {
      palette.item("Guides", "#cafe-three", "Café three");
    }
    palette.item(
        "Guides", SearchPalette.Item.of("#cafe-one", "Café one").withDescription("Espresso"));
    if (!synced) {
      palette.item("Guides", "#cafe-two", "Café two");
    }
    palette.item("Reference", "#api", "API");
    var search = LiveSearchPalette.of(palette);
    var section =
        LiveElement.of(Elements.section().ariaLabel("Search"))
            .child(
                Live.effect(
                    "sync",
                    services -> services.timeout(Duration.ofMinutes(1), () -> synced = true)))
            .child(search.triggerButton())
            .child(search);
    if (!synced) {
      section.child(
          Elements.button()
              .id(ElementRef.page("search.tip"))
              .tooltip(hint -> hint.text("More search details"))
              .text("Search tip"));
    }
    return section;
  }
}
