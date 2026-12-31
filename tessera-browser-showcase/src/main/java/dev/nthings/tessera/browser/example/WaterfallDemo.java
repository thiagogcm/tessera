package dev.nthings.tessera.browser.example;

import static dev.nthings.tessera.css.CssLength.px;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.BrowserServices;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveContext;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.visualization.LinkedSelection;
import dev.nthings.tessera.visualization.TimeNavigation;

final class WaterfallDemo {
  private final Checkout checkout;

  private WaterfallDemo(String host) {
    checkout = new Checkout(host);
  }

  private final LinkedSelection<String> selection = new LinkedSelection<>("request");
  private final TimeNavigation navigation = TimeNavigation.full(Checkout.FULL);
  private final RangeBrush brush = new RangeBrush(navigation);

  private boolean longest;

  static IntoElement fallback(String host) {
    var data = new Checkout(host);
    var panel =
        data.panel()
            .child(data.services(""))
            .child(data.rows(Checkout.FULL, "", "", false, (_, link) -> link));
    for (var row : data.trace.rows()) {
      panel.child(data.detail(row).id(row.value().detail()));
    }
    return panel;
  }

  static BrowserRoot mount(String host) {
    return BrowserRoot.mount(host, new WaterfallDemo(host)::view);
  }

  private void restore(BrowserServices services) {
    selection.select(
        checkout.trace.rows().stream()
            .filter(row -> services.element(row.value().detail()).fragmentTarget())
            .findFirst()
            .map(row -> row.key())
            .orElse("request"));
  }

  private LiveContent view(LiveContext context) {
    var root = context.root();
    var window = navigation.viewport().window();
    var selected = selection.selected();
    var inspector = Elements.aside().ariaLabel(checkout.label("Span details"));
    // Keep every public fragment addressable, including while the selected row is off screen.
    for (var row : checkout.trace.rows()) {
      inspector.child(Elements.span().id(row.value().detail()));
    }
    var pinned = checkout.trace.find(selected).orElseThrow();
    var card = checkout.detail(pinned).role(Role.STATUS);
    if (window.clip(pinned).isEmpty()) {
      card.child(
          Elements.strong("Outside the visible window")
              .block()
              .mt(px(8))
              .textColor(Checkout.Service.STOCK.color));
    }
    inspector.child(card);
    return LiveElement.of(checkout.panel())
        .child(checkout.services(selected))
        .child(brush.view(root))
        .child(
            LiveElement.of(Elements.div().flex().flexWrap().gap(px(8)))
                .child(
                    Ui.button(
                        "Zoom to span",
                        root.update(() ->
                            navigation.navigate(
                                navigation.viewport().brush(pinned.start(), pinned.end())))))
                .child(
                    Ui.button(
                        "Reset range",
                        root.update(() -> navigation.navigate(navigation.viewport().reset()))))
                .child(
                    Ui.button(
                        longest ? "Order by start" : "Longest first",
                        root.update(() -> longest = !longest))))
        .child(
            Live.compose(at ->
                checkout.rows(
                    window,
                    selected,
                    selection.highlighted(),
                    longest,
                    (key, link) -> at.place(LiveElement.of(link).highlight(root, selection, key)))))
        .child(inspector)
        .child(
            Live.effect(
                "selection",
                services -> {
                  services.onFragmentChange(() -> restore(services));
                  root.update(() -> restore(services)).run();
                }));
  }
}
